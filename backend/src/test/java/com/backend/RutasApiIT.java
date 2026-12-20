package com.backend;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.server.PathContainer;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Que toda familia de rutas que llaman la web y el móvil tenga un controlador.
 *
 * <p>Al juntar los módulos, un paquete que Spring no escanee no da ningún error:
 * la aplicación arranca y sus rutas responden 404.
 */
@EnabledIf(
        value = "com.backend.Docker#disponible",
        disabledReason = "Docker no está disponible: se omiten las pruebas de integración")
@DisplayName("Rutas de la API")
class RutasApiIT extends PruebaIntegracion {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping rutas;

    private boolean tieneControlador(String url) {
        PathContainer ruta = PathContainer.parsePath(url);
        return rutas.getHandlerMethods().keySet().stream()
                .flatMap(info -> info.getPathPatternsCondition().getPatterns().stream())
                .anyMatch(patron -> patron.matches(ruta));
    }

    @ParameterizedTest(name = "{0} tiene controlador")
    @ValueSource(strings = {
            "/api/productos",
            "/api/productos/42",
            "/api/categorias",
            "/api/marcas",
            "/api/guias",
            "/api/chatbot/mensaje",
            "/api/valoraciones/admin",
            "/api/sync/valoraciones",
            "/api/descubrimiento/home",
            "/api/descubrimiento/eventos",
            "/api/ia/estado",
            "/api/ia/busqueda/interpretar",
            "/api/auth/login",
            "/api/usuarios/1",
            "/api/roles",
            "/api/ubigeo/departamentos",
            "/api/colaboradores/solicitudes",
            "/api/carrito",
            "/api/pedidos/mios",
            "/api/metodos-pago",
            "/api/envios/mios",
            "/api/envios/tarifa",
            "/api/tienda",
            "/api/tiendas",
            "/api/tiendas/mia",
            "/api/envios/ventas",
            "/api/tiendas/admin",
            "/api/preguntas",
            "/api/pagos/preferencia",
    })
    void cadaFamiliaDeLaApiTieneControlador(String url) {
        assertThat(tieneControlador(url)).as("«%s» no la atiende nadie", url).isTrue();
    }

    @Test
    @DisplayName("el inventario NO se expone: solo lo mueve el checkout, desde dentro")
    void elInventarioNoSeExpone() {
        // Si algún día alguien lo añade «para probar», que se entere aquí: desde
        // el navegador se podría mover el stock de la tienda sin comprar nada.
        assertThat(rutas.getHandlerMethods().keySet().stream()
                .flatMap(info -> info.getPathPatternsCondition().getPatterns().stream())
                .map(Object::toString))
                .noneMatch(patron -> patron.startsWith("/api/inventario"));
    }
}
