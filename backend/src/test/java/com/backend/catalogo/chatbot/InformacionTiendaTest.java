package com.backend.catalogo.chatbot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.backend.catalogo.CondicionesDeCompra;
import com.backend.catalogo.CondicionesDeCompra.MedioDePago;
import com.backend.catalogo.tienda.TiendaService;
import com.backend.catalogo.tienda.dto.TiendaDtos.TiendaResponse;

/**
 * El chat decía un teléfono, el pie otro, y prometía cuotas que nadie ofrece. Ahora
 * solo puede repetir lo que está guardado.
 */
@DisplayName("Información de la tienda para el chat")
class InformacionTiendaTest {

    private TiendaService tienda;
    private CondicionesDeCompra condiciones;
    private InformacionTienda informacion;

    @BeforeEach
    void preparar() {
        tienda = mock(TiendaService.class);
        condiciones = mock(CondicionesDeCompra.class);
        when(condiciones.envioGratisDesde()).thenReturn(new BigDecimal("200.00"));
        when(condiciones.costoDeEnvio()).thenReturn(new BigDecimal("15.00"));
        when(condiciones.mediosDePago()).thenReturn(List.of(
                new MedioDePago("Contra entrega", "Efectivo al recibir")));
        informacion = new InformacionTienda(tienda, condiciones);
    }

    private void conContacto(String telefono, String correo) {
        when(tienda.obtener()).thenReturn(new TiendaResponse("SmartZone", "T", "P", null, null,
                "Entrega en Lima <Metropolitana>", telefono, null, correo, "Lunes a sábado", Map.of()));
    }

    @Test
    @DisplayName("el envío repite la tarifa que se cobra y lo que escribió la tienda, escapado")
    void envio() {
        conContacto(null, null);

        assertThat(informacion.envio()).contains("S/ 200").contains("S/ 15")
                .contains("Entrega en Lima &lt;Metropolitana&gt;");
    }

    @Test
    @DisplayName("los pagos son los métodos dados de alta, y ninguno más")
    void pago() {
        assertThat(informacion.pago()).contains("Contra entrega").contains("Efectivo al recibir")
                .doesNotContain("cuotas").doesNotContain("Transferencia");
    }

    @Test
    @DisplayName("sin métodos de pago no se inventa ninguno")
    void sinPagos() {
        when(condiciones.mediosDePago()).thenReturn(List.of());

        assertThat(informacion.pago()).doesNotContain("<b>Contra");
    }

    @Test
    @DisplayName("del contacto solo sale lo que está rellenado")
    void contacto() {
        conContacto("999 111 222", null);

        assertThat(informacion.contacto()).contains("999 111 222").contains("Lunes a sábado")
                .doesNotContain("Correo").doesNotContain("null");
    }

    @Test
    @DisplayName("al modelo le llega en texto, sin HTML ni entidades")
    void enTexto() {
        conContacto("999 111 222", "hola@tienda.pe");

        assertThat(informacion.enTexto()).contains("S/ 200").contains("hola@tienda.pe")
                .contains("<Metropolitana>").doesNotContain("<b>").doesNotContain("&lt;");
    }
}
