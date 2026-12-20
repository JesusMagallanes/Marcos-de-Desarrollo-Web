package com.backend.catalogo.tienda;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.backend.catalogo.tienda.dto.TiendaDtos.TiendaRequest;

import jakarta.validation.Validation;
import jakarta.validation.Validator;

/** Estos datos acaban en enlaces de la web: lo que entre tiene que ser seguro. */
@DisplayName("Validación de los datos de la tienda")
class TiendaRequestTest {

    private final Validator validador = Validation.buildDefaultValidatorFactory().getValidator();

    private static TiendaRequest con(String portada, String whatsapp, Map<RedSocial, String> redes) {
        return new TiendaRequest("SmartZone", "Titular", "Presentación", portada, null, null, null,
                whatsapp, null, null, redes);
    }

    @Test
    @DisplayName("una ficha correcta pasa, y el WhatsApp se queda en dígitos")
    void correcta() {
        TiendaRequest r = con("/Img/a.webp", "+51 905 187 817",
                Map.of(RedSocial.INSTAGRAM, "https://www.instagram.com/x"));

        assertThat(validador.validate(r)).isEmpty();
        assertThat(r.whatsapp()).isEqualTo("51905187817");
    }

    @ParameterizedTest
    @ValueSource(strings = {"javascript:alert(1)", "http://sin-cifrar.com", "facebook.com/x"})
    @DisplayName("una red social tiene que ser un enlace https")
    void redInsegura(String url) {
        assertThat(validador.validate(con(null, null, Map.of(RedSocial.FACEBOOK, url)))).isNotEmpty();
    }

    @Test
    @DisplayName("la foto de portada no admite un esquema peligroso")
    void portadaInsegura() {
        assertThat(validador.validate(con("javascript:alert(1)", null, Map.of()))).isNotEmpty();
    }

    @Test
    @DisplayName("un WhatsApp sin código de país no abre ningún chat: se rechaza")
    void whatsappCorto() {
        assertThat(validador.validate(con(null, "1234", Map.of()))).isNotEmpty();
    }
}
