package com.backend.catalogo.atributo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.backend.catalogo.atributo.Atributo.Tipo;

@DisplayName("Valores de la ficha técnica")
class FichaTecnicaTest {

    private static Atributo atributo(Tipo tipo, String unidad) {
        return Atributo.builder().codigo("x").nombre("X").tipo(tipo).unidad(unidad).build();
    }

    @ParameterizedTest(name = "{1} en {0} es {2}")
    @CsvSource({
            "GB, 16 GB, 16",
            "GB, 2 TB, 2048",
            "kg, 141 g, 0.141",
            "kg, '1,24 kg', 1.24",
            "meses, 2 años, 24",
            "pulgadas, 15.6 pulgadas, 15.6",
            "Hz, 120, 120",
    })
    void numeros(String unidad, String escrito, String esperado) {
        assertThat(FichaTecnica.valorDe(atributo(Tipo.NUMERO, unidad), escrito)).contains(esperado);
    }

    @Test
    @DisplayName("un número que no es número no crea filtro")
    void sinNumero() {
        assertThat(FichaTecnica.valorDe(atributo(Tipo.NUMERO, "GB"), "según modelo")).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"Sí, Sí", "'si, por USB-C', Sí", "NO, No"})
    void booleanos(String escrito, String esperado) {
        assertThat(FichaTecnica.valorDe(atributo(Tipo.BOOLEANO, null), escrito)).contains(esperado);
    }

    @Test
    @DisplayName("«Sin datos» no es que sí")
    void booleanoDudoso() {
        assertThat(FichaTecnica.valorDe(atributo(Tipo.BOOLEANO, null), "Sin datos")).isEmpty();
    }
}
