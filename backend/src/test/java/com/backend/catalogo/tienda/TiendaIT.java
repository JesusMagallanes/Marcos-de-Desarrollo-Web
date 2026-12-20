package com.backend.catalogo.tienda;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import com.backend.PruebaIntegracion;
import com.backend.catalogo.tienda.dto.TiendaDtos.PreguntaRequest;
import com.backend.catalogo.tienda.dto.TiendaDtos.PreguntaResponse;
import com.backend.catalogo.tienda.dto.TiendaDtos.TiendaRequest;
import com.backend.catalogo.tienda.dto.TiendaDtos.TiendaResponse;
import com.backend.shared.error.RecursoNoEncontradoException;

/** Los datos de la tienda y sus preguntas frecuentes, contra la base de verdad. */
@EnabledIf(
        value = "com.backend.Docker#disponible",
        disabledReason = "Docker no está disponible: se omiten las pruebas de integración")
@Transactional
@DisplayName("Datos de la tienda")
class TiendaIT extends PruebaIntegracion {

    @Autowired
    private TiendaService tienda;

    @Autowired
    private PreguntaFrecuenteService preguntas;

    private static TiendaRequest datos(String telefono, Map<RedSocial, String> redes) {
        return new TiendaRequest("SmartZone", "Titular", "Presentación", "/Img/fotos/cuarto.webp",
                "Quiénes somos", "Entrega en Lima", telefono, "51905187817", "hola@tienda.pe",
                "Lunes a sábado", redes);
    }

    @Test
    @DisplayName("la migración deja la ficha lista, sin redes inventadas")
    void sembrada() {
        TiendaResponse t = tienda.obtener();

        assertThat(t.nombre()).isEqualTo("SmartZone");
        assertThat(t.titular()).isNotBlank();
        assertThat(t.redes()).isEmpty();
    }

    @Test
    @DisplayName("lo que se guarda en el panel es lo que se lee después")
    void actualizar() {
        tienda.actualizar(datos("999 888 777",
                Map.of(RedSocial.TIKTOK, "https://www.tiktok.com/@smartzone")));

        TiendaResponse t = tienda.obtener();
        assertThat(t.telefono()).isEqualTo("999 888 777");
        assertThat(t.redes()).containsExactly(
                Map.entry(RedSocial.TIKTOK, "https://www.tiktok.com/@smartzone"));
    }

    @Test
    @DisplayName("una red que se deja en blanco desaparece, y un dato vacío queda nulo")
    void vaciar() {
        tienda.actualizar(datos("999 888 777",
                Map.of(RedSocial.FACEBOOK, "https://www.facebook.com/smartzone")));
        tienda.actualizar(datos("  ", Map.of(RedSocial.FACEBOOK, "")));

        assertThat(tienda.obtener().redes()).isEmpty();
        assertThat(tienda.obtener().telefono()).isNull();
    }

    @Test
    @DisplayName("el público solo ve las preguntas publicadas, en su orden")
    void preguntasPublicadas() {
        preguntas.crear(new PreguntaRequest("¿Segunda?", "Sí", 901, true));
        preguntas.crear(new PreguntaRequest("¿Primera?", "Sí", 900, true));
        preguntas.crear(new PreguntaRequest("¿Borrador?", "No", 899, false));

        assertThat(preguntas.listarPublicadas()).extracting(PreguntaResponse::pregunta)
                .doesNotContain("¿Borrador?")
                .containsSubsequence("¿Primera?", "¿Segunda?");
        assertThat(preguntas.listarTodas()).extracting(PreguntaResponse::pregunta)
                .contains("¿Borrador?");
    }

    @Test
    @DisplayName("editar y borrar una pregunta; la que no existe es un 404")
    void editarYBorrar() {
        Long id = preguntas.crear(new PreguntaRequest("¿Vieja?", "Sí", 900, true)).id();

        assertThat(preguntas.actualizar(id, new PreguntaRequest("¿Nueva?", "No", 5, false)).pregunta())
                .isEqualTo("¿Nueva?");

        preguntas.eliminar(id);
        assertThatThrownBy(() -> preguntas.eliminar(id))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }
}
