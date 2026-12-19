package com.backend.shared.seguridad;

import java.io.IOException;
import java.time.Duration;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.backend.shared.metricas.MetricasSeguridad;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Aplica cupos por IP, distintos según lo caro que sea abusar de cada endpoint.
 *
 * <p>Antes había dos barreras, la del gateway y la de cada servicio, con números
 * distintos para lo mismo. Aquí queda una, y en cada caso se conserva el cupo más
 * estrecho de los dos, que es el que de verdad se aplicaba.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@RequiredArgsConstructor
@Slf4j
public class RateLimitFilter extends OncePerRequestFilter {

    private final LimitadorPeticiones limitador;
    private final MetricasSeguridad metricas;
    private final IpCliente ipCliente;

    private record Cupo(String ambito, int maximo, Duration ventana) {
    }

    /* ── Cuentas ── */

    private static final Cupo LOGIN = new Cupo("login", 10, Duration.ofMinutes(15));
    private static final Cupo REGISTRO = new Cupo("registro", 5, Duration.ofHours(1));

    /**
     * Pedir un código manda un correo: cupo estrecho, para que nadie use la tienda
     * para llenar el buzón de otro. Hay además un cupo por correo en
     * RecuperacionClaveService, porque este se esquiva cambiando de IP.
     */
    private static final Cupo RECUPERAR = new Cupo("recuperar", 5, Duration.ofHours(1));

    /**
     * Probar códigos. Cada código admite 5 intentos; este cupo frena además a quien
     * pide códigos nuevos para seguir probando.
     */
    private static final Cupo RESTABLECER = new Cupo("restablecer", 10, Duration.ofMinutes(15));

    /** El resto de lo que cambia una sesión (refresco, cierre) y el baile de OAuth. */
    private static final Cupo AUTENTICACION = new Cupo("autenticacion", 20, Duration.ofMinutes(15));

    /**
     * Subida de documentos de identidad. Cada petición trae hasta 5 MB. Quien acota
     * el DISCO es el índice único de la migración (un archivo por tipo y usuario);
     * esto frena el ancho de banda. El trámite pide tres archivos: 30 cada diez
     * minutos dejan repetir de sobra los que salgan borrosos.
     */
    private static final String RUTA_ADJUNTOS = "/api/colaboradores/solicitudes/adjuntos";
    private static final Cupo ADJUNTOS = new Cupo("adjuntos", 30, Duration.ofMinutes(10));

    /* ── Catálogo ── */

    private static final Cupo CHATBOT = new Cupo("chatbot", 30, Duration.ofMinutes(1));

    /**
     * Las funciones de IA cuestan dinero por llamada al proveedor. Sin cupo propio, el
     * general de lectura permitiría a un solo cliente gastar el presupuesto del mes en
     * una tarde.
     */
    private static final Cupo IA = new Cupo("ia", 20, Duration.ofMinutes(1));

    /**
     * Las valoraciones son el único texto libre que un cliente cualquiera puede publicar
     * a la vista de todos: es la vía natural para inundar de spam las fichas. Diez al
     * minuto sobran para quien opina de verdad y no dan para una campaña.
     */
    private static final Cupo VALORACION = new Cupo("valoracion", 10, Duration.ofMinutes(1));

    /**
     * Subir fotos de producto. El tamaño ya acota cada archivo; esto acota cuántos. Las
     * huérfanas tardan una semana en purgarse.
     */
    private static final Cupo SUBIDA = new Cupo("subida", 30, Duration.ofMinutes(10));

    /* ── Compras ── */

    private static final Cupo PAGOS = new Cupo("pagos", 20, Duration.ofMinutes(10));

    /**
     * El webhook de la pasarela no es una persona: son todas las notificaciones de todas
     * las compras, y llegan desde el puñado de IPs de MercadoPago. Con el cupo de «pagos»
     * se bloquearían entre ellas, y una notificación perdida es una venta sin cerrar. No
     * se deja sin límite porque cada llamada consulta la API de MercadoPago.
     */
    private static final Cupo WEBHOOK = new Cupo("webhook", 300, Duration.ofMinutes(1));
    private static final Cupo CARRITO = new Cupo("carrito", 200, Duration.ofMinutes(1));

    /* ── Todo lo demás ── */

    private static final Cupo ESCRITURA = new Cupo("escritura", 120, Duration.ofMinutes(1));
    private static final Cupo LECTURA = new Cupo("lectura", 600, Duration.ofMinutes(1));

    @Override
    protected void doFilterInternal(HttpServletRequest peticion,
            HttpServletResponse respuesta,
            FilterChain cadena) throws ServletException, IOException {

        Cupo cupo = cupoDe(peticion);
        String ip = ipCliente.de(peticion);
        String clave = ip + "|" + cupo.ambito();

        if (!limitador.permitir(clave, cupo.maximo(), cupo.ventana())) {
            long reintentar = limitador.segundosParaReintentar(clave, cupo.maximo(), cupo.ventana());
            metricas.rateLimitBloqueado(cupo.ambito());
            log.warn("Cupo '{}' excedido desde {} en {}", cupo.ambito(), ip, peticion.getRequestURI());
            rechazar(respuesta, reintentar);
            return;
        }

        cadena.doFilter(peticion, respuesta);
    }

    private Cupo cupoDe(HttpServletRequest peticion) {
        String ruta = peticion.getRequestURI();
        boolean esLectura = "GET".equals(peticion.getMethod());

        if (ruta.startsWith("/oauth2/")) {
            return AUTENTICACION;
        }
        /*
         * Solo lo que cambia estado. `/yo` la pide el arranque de la aplicación en cada
         * carga de página y `/proveedores` el formulario de acceso: si gastaran estos
         * cupos, una oficina tras una sola salida a internet se quedaría sin poder
         * entrar por haber navegado.
         */
        if (ruta.startsWith("/api/auth/") && !esLectura) {
            if (ruta.startsWith("/api/auth/login")) return LOGIN;
            if (ruta.startsWith("/api/auth/registrar")) return REGISTRO;
            if (ruta.startsWith("/api/auth/recuperar")) return RECUPERAR;
            if (ruta.startsWith("/api/auth/restablecer")) return RESTABLECER;
            return AUTENTICACION;
        }
        // Solo la SUBIDA: con la descarga dentro, el administrador no podría revisar
        // una bandeja con varias solicitudes.
        if (ruta.startsWith(RUTA_ADJUNTOS) && "POST".equals(peticion.getMethod())) {
            return ADJUNTOS;
        }
        if (ruta.startsWith("/api/chatbot/")) {
            return CHATBOT;
        }
        // El estado no llama al modelo: no gasta el cupo de IA.
        // «¿Por qué veo esto?» vive en descubrimiento, pero también llama al modelo.
        if ((ruta.startsWith("/api/ia/") && !ruta.equals("/api/ia/estado"))
                || ruta.startsWith("/api/descubrimiento/por-que/")) {
            return IA;
        }
        // Solo las escrituras: leer reseñas es tráfico normal. La moderación del panel
        // (aprobar en lote) tampoco cuenta.
        if (ruta.contains("/valoraciones") && !ruta.startsWith("/api/valoraciones/admin") && !esLectura) {
            return VALORACION;
        }
        // Solo la subida; ver una foto es tráfico normal de la vitrina.
        if (ruta.equals("/api/productos/imagenes") && "POST".equals(peticion.getMethod())) {
            return SUBIDA;
        }
        // Antes que el de pagos: `/api/pagos/webhook` empieza igual.
        if (ruta.equals("/api/pagos/webhook")) {
            return WEBHOOK;
        }
        // Este tope cuenta por IP; el que cuenta por comprador lo pone PagoController.
        if (ruta.startsWith("/api/pagos/")) {
            return PAGOS;
        }
        if (ruta.startsWith("/api/carrito")) {
            return CARRITO;
        }
        return esLectura ? LECTURA : ESCRITURA;
    }

    /**
     * El healthcheck y los ficheros de la web no consumen cupo. La API siempre: se mira
     * antes que la extensión, para que terminar una ruta en `.js` no sirva de salida.
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest peticion) {
        String ruta = peticion.getRequestURI();
        if (ruta.startsWith("/api/") || ruta.startsWith("/oauth2/")) {
            return false;
        }
        return ruta.startsWith("/actuator/health")
                || ruta.equals("/")
                || ruta.equals("/index.html")
                || ruta.startsWith("/Img/")
                || ruta.startsWith("/assets/")
                || ruta.endsWith(".js")
                || ruta.endsWith(".css")
                || ruta.endsWith(".ico");
    }

    private void rechazar(HttpServletResponse respuesta, long reintentar) throws IOException {
        respuesta.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        respuesta.setHeader("Retry-After", String.valueOf(reintentar));
        respuesta.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        respuesta.setCharacterEncoding("UTF-8");
        respuesta.getWriter().write("""
                {"type":"about:blank","title":"Demasiadas peticiones","status":429,\
                "detail":"Has hecho demasiadas peticiones. Espera %d segundos."}"""
                .formatted(reintentar));
    }
}
