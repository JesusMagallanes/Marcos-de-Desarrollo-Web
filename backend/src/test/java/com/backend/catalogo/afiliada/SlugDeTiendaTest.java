package com.backend.catalogo.afiliada;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.backend.shared.validacion.Limites;

@DisplayName("Dirección de la página de una tienda")
class SlugDeTiendaTest {

    @ParameterizedTest(name = "«{0}» → {1}")
    @CsvSource({
            "Tecno Lima, tecno-lima",
            "Tecno Ñandú & Cía., tecno-nandu-cia",
            "  ¡PC  Gamer!  , pc-gamer",
            "商店, tienda",
    })
    void seSacaDelNombre(String nombre, String slug) {
        assertThat(TiendaAfiliadaService.slugDe(nombre)).isEqualTo(slug);
    }

    @Test
    @DisplayName("un nombre larguísimo cabe, y deja sitio para el número que desempata")
    void nombreLargo() {
        String slug = TiendaAfiliadaService.slugDe("tienda ".repeat(17));

        assertThat(slug).hasSizeLessThanOrEqualTo(100).matches(Limites.SLUG).doesNotEndWith("-");
    }
}
