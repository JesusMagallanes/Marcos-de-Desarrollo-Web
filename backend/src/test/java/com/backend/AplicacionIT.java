package com.backend;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * La aplicación entera, arrancada y respondiendo por HTTP.
 *
 * <p>Lo que no alcanzan las unitarias: que los filtros y las cadenas de seguridad
 * estén MONTADOS de verdad y en el orden que se cree. {@code RateLimitFilter} se
 * puede probar suelto —y se prueba—, pero eso no dice nada de si Spring lo llama.
 *
 * <p>El cliente es el del JDK a propósito. Bastaría {@code TestRestTemplate},
 * pero en Spring Boot 4 vive en un artefacto aparte y no se va a añadir una
 * dependencia para unas pocas peticiones.
 */
@EnabledIf(
        value = "com.backend.Docker#disponible",
        disabledReason = "Docker no está disponible: se omiten las pruebas de integración")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DisplayName("La aplicación en marcha")
class AplicacionIT extends PruebaIntegracion {

    @LocalServerPort
    private int puerto;

    private final HttpClient cliente = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private HttpResponse<String> pedir(String metodo, String ruta)
            throws IOException, InterruptedException {

        HttpRequest.BodyPublisher cuerpo = "POST".equals(metodo)
                ? HttpRequest.BodyPublishers.ofString("{}")
                : HttpRequest.BodyPublishers.noBody();

        HttpRequest peticion = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + puerto + ruta))
                .header("Content-Type", "application/json")
                .method(metodo, cuerpo)
                .timeout(Duration.ofSeconds(10))
                .build();

        return cliente.send(peticion, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    @DisplayName("los intentos de acceso se cortan al pasarse del cupo")
    void elCupoDeAccesoSeAplicaEnLaCadenaReal() throws Exception {
        HttpResponse<String> ultima = null;
        for (int i = 0; i < 11; i++) {
            ultima = pedir("POST", "/api/auth/login");
        }

        assertThat(ultima).isNotNull();
        assertThat(ultima.statusCode())
                .as("el filtro esta enganchado de verdad, no solo probado suelto")
                .isEqualTo(429);
        assertThat(ultima.headers().firstValue("Retry-After"))
                .as("se le dice al cliente cuando volver")
                .isPresent();
    }

    @Test
    @DisplayName("navegar no gasta intentos de acceso")
    void lasLecturasDeAuthNoConsumenElCupoDeAcceso() throws Exception {
        /*
         * `/proveedores` se pide al pintar el formulario de acceso y `/yo` en
         * cada carga de pagina. Cuando gastaban el cupo de autenticacion, en un
         * locutorio o una oficina detras de una sola salida a internet la gente
         * se quedaba sin poder entrar por haber navegado. Cuarenta lecturas son
         * el doble del cupo viejo: si alguien vuelve a juntarlos, esto se cae.
         */
        for (int i = 0; i < 40; i++) {
            assertThat(pedir("GET", "/api/auth/proveedores").statusCode())
                    .as("lectura numero %d", i + 1)
                    .isEqualTo(200);
        }
    }

    /**
     * El service worker lleva su propia CSP y el resto la del HTML, y cada
     * respuesta lleva UNA. Si llevara las dos, el navegador aplica la
     * intersección y el worker vuelve a quedarse sin poder traer las fotos de
     * producto de otros dominios: el fallo silencioso que esto arregló.
     */
    @Test
    @DisplayName("el service worker recibe su CSP y el índice la suya, nunca las dos")
    void cadaRespuestaLlevaUnaSolaCsp() throws Exception {
        List<String> delWorker = pedir("GET", "/ngsw-worker.js").headers()
                .allValues("Content-Security-Policy");
        List<String> delIndice = pedir("GET", "/").headers()
                .allValues("Content-Security-Policy");

        assertThat(delWorker).hasSize(1);
        assertThat(delWorker.get(0))
                .contains("connect-src 'self' https:")
                .doesNotContain("script-src");

        assertThat(delIndice).hasSize(1);
        assertThat(delIndice.get(0))
                .contains("script-src 'self'")
                .contains("connect-src 'self';");
    }

    @ParameterizedTest(name = "{0} es pública")
    @ValueSource(strings = {"/api/productos", "/api/categorias", "/api/ubigeo/departamentos",
            "/api/auth/proveedores", "/api/ia/estado", "/api/tienda", "/api/preguntas",
            "/api/metodos-pago", "/api/envios/tarifa", "/actuator/health"})
    void laVitrinaNoPideSesion(String ruta) throws Exception {
        assertThat(pedir("GET", ruta).statusCode()).isEqualTo(200);
    }

    @ParameterizedTest(name = "{0} pide sesión")
    @ValueSource(strings = {"/api/carrito", "/api/pedidos/mios", "/api/envios/mios", "/api/usuarios",
            "/api/roles", "/api/guias/admin", "/api/preguntas/admin/todas", "/api/envios", "/api/valoraciones/admin", "/api/productos/mios",
            "/api/productos/moderacion", "/api/inventario/precios", "/actuator/prometheus",
            "/api/una-ruta-que-no-existe"})
    void loDemasEstaCerradoPorDefecto(String ruta) throws Exception {
        HttpResponse<String> respuesta = pedir("GET", ruta);

        assertThat(respuesta.statusCode()).isEqualTo(401);
        assertThat(respuesta.headers().firstValue("Content-Type").orElse(""))
                .contains("application/problem+json");
    }

    @Test
    @DisplayName("leer los métodos de pago es público; tocarlos, o tocar la tienda, no")
    void leerNoEsEscribir() throws Exception {
        assertThat(pedir("POST", "/api/metodos-pago").statusCode()).isEqualTo(401);
        assertThat(pedir("POST", "/api/preguntas").statusCode()).isEqualTo(401);
        assertThat(pedir("PUT", "/api/tienda").statusCode()).isEqualTo(401);
    }

    @Test
    @DisplayName("la tarifa que se anuncia es la que se cobra")
    void tarifaPublica() throws Exception {
        assertThat(pedir("GET", "/api/envios/tarifa").body())
                .contains("\"umbralGratis\":200.00").contains("\"costo\":15.00");
    }
}
