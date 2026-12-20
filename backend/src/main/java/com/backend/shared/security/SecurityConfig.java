package com.backend.shared.security;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;

import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ContentSecurityPolicyHeaderWriter;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import com.backend.shared.seguridad.AccesoMetricas;
import com.backend.shared.seguridad.CabecerasSeguridad;
import com.backend.usuarios.auth.oauth.OAuth2FailureHandler;
import com.backend.usuarios.auth.oauth.OAuth2SuccessHandler;

import lombok.RequiredArgsConstructor;

/**
 * Tres cadenas, en este orden:
 *
 * <ol>
 *   <li>el baile con Google y Facebook, que necesita sesión;
 *   <li>la API, sin estado y <b>cerrada por defecto</b>: lo que no se abre aquí pide
 *       sesión;
 *   <li>la web (bundle de Angular), pública.
 * </ol>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@EnableConfigurationProperties(JwtProperties.class)
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtProperties propiedades;

    /**
     * Secreto del recolector de metricas. Vacio (lo normal en desarrollo) deja
     * `/actuator/prometheus` solo con rol de ADMINISTRADOR.
     */
    @Value("${seguridad.metricas.token:}")
    private String tokenMetricas;

    /**
     * CSP del HTML.
     *
     * La directiva que hace el trabajo es `script-src 'self'`: solo se ejecuta
     * JavaScript servido por este mismo origen. Sin 'unsafe-inline' y sin
     * 'unsafe-eval', así que un `<script>` inyectado en un campo de texto, un
     * `onerror=` en una imagen o un bundle traído de otro dominio no llegan a
     * ejecutarse aunque alguien consiga escribirlos en el DOM.
     *
     * `style-src` sí necesita 'unsafe-inline': el index.html lleva la pantalla de
     * carga en un <style> embebido y Angular inyecta estilos de componente en
     * tiempo de ejecución. Los estilos no ejecutan código, y el riesgo real
     * (exfiltrar datos por selectores) queda tapado porque `connect-src` y
     * `default-src` están cerrados a 'self'.
     */
    private static final String CSP_SPA = String.join("; ",
            "default-src 'self'",
            "script-src 'self'",
            "script-src-attr 'none'",
            "style-src 'self' 'unsafe-inline'",
            // Las fotos de producto son URLs https arbitrarias que carga el admin.
            "img-src 'self' data: https:",
            "font-src 'self' data:",
            "connect-src 'self'",
            "frame-src 'none'",
            "frame-ancestors 'none'",
            "worker-src 'self'",
            "manifest-src 'self'",
            "base-uri 'self'",
            "form-action 'self'",
            "object-src 'none'");

    /** El script del service worker de Angular. */
    private static final String RUTA_SERVICE_WORKER = "/ngsw-worker.js";

    /**
     * CSP del service worker, que NO es la del HTML.
     *
     * Un service worker vuelve a emitir con `fetch()` cada petición de la
     * página que intercepta, y `fetch()` cae bajo `connect-src`. Con la CSP de
     * arriba —`connect-src 'self'`— el worker no podía traer las fotos de
     * producto alojadas en otros dominios, que la página SÍ puede cargar por
     * `img-src https:`: en la primera visita se veían, y desde la segunda, ya
     * con el worker controlando, fallaban todas.
     *
     * No amplía nada: el worker solo reenvía peticiones que la página inició, y
     * esas siguen limitadas por la CSP del documento.
     */
    private static final String CSP_SERVICE_WORKER = String.join("; ",
            "default-src 'self'",
            "connect-src 'self' https:",
            "img-src 'self' data: https:");

    /**
     * A02: factor de coste 12 en lugar del 10 por defecto. Encarece el ataque por
     * diccionario si alguna vez se filtra la tabla de usuarios.
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    AuthenticationManager authenticationManager(UserDetailsService detalles, PasswordEncoder codificador) {
        DaoAuthenticationProvider proveedor = new DaoAuthenticationProvider(detalles);
        proveedor.setPasswordEncoder(codificador);
        return new ProviderManager(proveedor);
    }

    /**
     * A02/A08: además de la firma se exige caducidad, emisor y audiencia. Un token
     * emitido para otro sistema con la misma clave no sirve aquí.
     */
    @Bean
    JwtDecoder jwtDecoder() {
        SecretKeySpec clave = new SecretKeySpec(
                propiedades.secreto().getBytes(StandardCharsets.UTF_8), "HmacSHA256");

        NimbusJwtDecoder decodificador = NimbusJwtDecoder.withSecretKey(clave)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

        decodificador.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(),
                new JwtIssuerValidator(propiedades.emisor()),
                new JwtClaimValidator<List<String>>(JwtClaimNames.AUD,
                        aud -> aud != null && aud.contains(propiedades.audiencia()))));

        return decodificador;
    }

    /**
     * Traduce los claims del token a autoridades: `rol` (una cadena) en
     * {@code ROLE_x} y `permisos` (una lista de códigos) en {@code PERMISO_x}. Los
     * @PreAuthorize se escriben contra los permisos, para que un rol creado desde el
     * panel funcione sin tocar el código.
     */
    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter rol = new JwtGrantedAuthoritiesConverter();
        rol.setAuthorityPrefix("ROLE_");
        rol.setAuthoritiesClaimName("rol");

        JwtGrantedAuthoritiesConverter permisos = new JwtGrantedAuthoritiesConverter();
        permisos.setAuthorityPrefix("PERMISO_");
        permisos.setAuthoritiesClaimName("permisos");

        JwtAuthenticationConverter convertidor = new JwtAuthenticationConverter();
        convertidor.setJwtGrantedAuthoritiesConverter(
                jwt -> Stream.concat(
                        rol.convert(jwt).stream(),
                        permisos.convert(jwt).stream()).toList());
        return convertidor;
    }

    /** Cadena 1: solo el handshake con Google y Facebook. */
    @Bean
    @Order(1)
    SecurityFilterChain cadenaOAuth(HttpSecurity http,
            ObjectProvider<ClientRegistrationRepository> registros,
            OAuth2SuccessHandler successHandler,
            OAuth2FailureHandler failureHandler) throws Exception {

        http
                .securityMatcher("/oauth2/**", "/login/oauth2/**")
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                // IF_REQUIRED, no STATELESS: sin sesión se pierde el parámetro
                // `state` y el callback falla con "authorization_request_not_found".
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED));

        // Sin credenciales no hay proveedores registrados. En vez de tumbar el
        // arranque, se cierran esas rutas y la tienda funciona sin login social.
        if (registros.getIfAvailable() != null) {
            http
                    .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                    .oauth2Login(oauth -> oauth
                            .successHandler(successHandler)
                            .failureHandler(failureHandler));
        } else {
            http.authorizeHttpRequests(auth -> auth.anyRequest().denyAll());
        }

        return http.build();
    }

    /** Cadena 2: la API, totalmente stateless. */
    @Bean
    @Order(2)
    SecurityFilterChain cadenaApi(HttpSecurity http, JwtAuthenticationConverter convertidor,
            RespuestasSeguridad respuestas) throws Exception {
        http
                .securityMatcher("/api/**", "/actuator/**")
                // CSRF deshabilitado es correcto AQUÍ porque la autenticación
                // va por cabecera Authorization, no por cookie: el navegador no
                // adjunta el token de forma automática, así que no hay vector CSRF.
                .csrf(csrf -> csrf.disable())
                // Toma el bean CorsConfigurationSource de CorsConfig: lista blanca
                // de orígenes, sin comodines y sin credenciales.
                .cors(Customizer.withDefaults())
                .headers(CabecerasSeguridad.paraApi())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth

                        /* ── Cuentas ── */

                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/registrar",
                                "/api/auth/refresh", "/api/auth/logout",
                                // Recuperar la clave es, por definición, para quien no puede entrar.
                                "/api/auth/recuperar", "/api/auth/restablecer")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/proveedores").permitAll()
                        // El ubigeo del Peru es un catalogo publico del INEI, igual
                        // para todos. Pedir sesion para pintar una lista de 25
                        // departamentos solo estorbaria en el registro.
                        .requestMatchers(HttpMethod.GET, "/api/ubigeo/**").permitAll()

                        /* ── Catálogo: EL ORDEN IMPORTA ── */

                        // Estas van ANTES que la vitrina pública: cuelgan de los
                        // mismos prefijos y también son GET, así que la regla pública se
                        // las tragaría. Las anotaciones de los controladores ya las
                        // protegen, pero un permiso que solo vive en una anotación
                        // desaparece el día que alguien la quita al refactorizar.
                        .requestMatchers("/api/guias/admin/**").hasAuthority("PERMISO_GUIAS_GESTIONAR")
                        .requestMatchers("/api/preguntas/admin/**").hasAuthority("PERMISO_TIENDA_GESTIONAR")
                        .requestMatchers("/api/valoraciones/admin/**").hasAuthority("PERMISO_VALORACIONES_GESTIONAR")
                        .requestMatchers("/api/productos/mios/**").hasAuthority("PERMISO_PRODUCTOS_PROPIOS")
                        .requestMatchers("/api/productos/moderacion/**").hasAuthority("PERMISO_PRODUCTOS_GESTIONAR")
                        .requestMatchers("/api/tiendas/mia").hasAuthority("PERMISO_PRODUCTOS_PROPIOS")
                        .requestMatchers("/api/tiendas/admin/**")
                        .hasAnyAuthority("PERMISO_USUARIOS_GESTIONAR", "PERMISO_PRODUCTOS_GESTIONAR")
                        // Subir una foto: quien puede publicar, sea la tienda o un
                        // colaborador, o quien edita las categorías y la portada. Verla (GET) es público, como el resto de la vitrina.
                        .requestMatchers(HttpMethod.POST, "/api/productos/imagenes")
                        .hasAnyAuthority("PERMISO_PRODUCTOS_GESTIONAR", "PERMISO_PRODUCTOS_PROPIOS",
                                "PERMISO_CATEGORIAS_GESTIONAR", "PERMISO_TIENDA_GESTIONAR")
                        // Vitrina pública: cualquiera puede navegar el catálogo y leer
                        // las guías de ayuda que estén publicadas.
                        .requestMatchers(HttpMethod.GET, "/api/productos/**", "/api/categorias/**",
                                "/api/marcas/**", "/api/guias", "/api/guias/*",
                                "/api/valoraciones/top", "/api/tienda", "/api/preguntas",
                                "/api/tiendas", "/api/tiendas/*", "/api/tiendas/*/productos",
                                // Cómo se paga y cuánto cuesta el envío se mira ANTES de
                                // tener cuenta, y la web lo enseña en el pie.
                                "/api/metodos-pago", "/api/envios/tarifa")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/chatbot/**").permitAll()
                        // IA aplicada: lo que usa un visitante es público; redactar y
                        // moderar exigen permiso en el propio controlador.
                        .requestMatchers(HttpMethod.GET, "/api/ia/estado",
                                "/api/ia/productos/*/resumen-resenas").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/ia/busqueda/**", "/api/ia/comparar",
                                "/api/ia/carrito/complementos", "/api/ia/productos/*/preguntar").permitAll()
                        /*
                         * Descubrimiento: publico A PROPOSITO, lecturas y escrituras.
                         *
                         * El caso de uso es literalmente el visitante que entra «solo a
                         * mirar» sin cuenta, y exigir sesion para registrar sus eventos
                         * dejaria al sistema sin la senal que vino a capturar.
                         *
                         * Que sea publico NO significa que cualquiera vea lo de otro: el
                         * sujeto lo resuelve el servidor y, cuando hay JWT, la cabecera
                         * `X-Sujeto` se ignora. Ver DescubrimientoController.resolver.
                         */
                        .requestMatchers("/api/descubrimiento/**").permitAll()

                        /* ── Compras: todo con sesión, salvo el aviso de la pasarela ── */

                        // El webhook lo llama MercadoPago, no el navegador: se valida
                        // por firma dentro del controlador, no por JWT.
                        .requestMatchers("/api/pagos/webhook").permitAll()

                        /* ── Operación ── */

                        .requestMatchers("/actuator/health").permitAll()
                        // Las métricas revelan volumen, intentos de login y errores: un
                        // administrador con su JWT, o el recolector con METRICAS_TOKEN.
                        .requestMatchers("/actuator/prometheus")
                        .access(AccesoMetricas.conTokenOAdministrador(tokenMetricas))

                        .anyRequest().authenticated())
                // 401 y 403 con el mismo formato RFC 7807 que el resto de errores.
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(respuestas)
                        .accessDeniedHandler(respuestas))
                .oauth2ResourceServer(oauth -> oauth
                        .authenticationEntryPoint(respuestas)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(convertidor)));

        return http.build();
    }

    private static RequestMatcher esServiceWorker() {
        return PathPatternRequestMatcher.withDefaults().matcher(RUTA_SERVICE_WORKER);
    }

    /** Cadena 3: el bundle de Angular y las rutas de su router. Todo público. */
    @Bean
    @Order(3)
    SecurityFilterChain cadenaWeb(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .headers(headers -> headers
                        .contentTypeOptions(Customizer.withDefaults())
                        .frameOptions(frame -> frame.deny())
                        .referrerPolicy(ref -> ref.policy(
                                ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        // Dos CSP, una por tipo de respuesta, cada una a lo suyo. Con
                        // `.contentSecurityPolicy(...)` global más una segunda cabecera
                        // para el worker se mandarían las dos y el navegador aplica la
                        // intersección: el worker seguiría bloqueado.
                        .addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(
                                esServiceWorker(),
                                new ContentSecurityPolicyHeaderWriter(CSP_SERVICE_WORKER)))
                        .addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(
                                new NegatedRequestMatcher(esServiceWorker()),
                                new ContentSecurityPolicyHeaderWriter(CSP_SPA)))
                        .httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(true)
                                .maxAgeInSeconds(31_536_000))
                        .permissionsPolicyHeader(pp -> pp
                                .policy("camera=(), microphone=(), geolocation=(), payment=(self)")))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());

        return http.build();
    }
}
