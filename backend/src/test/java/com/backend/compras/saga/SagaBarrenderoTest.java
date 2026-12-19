package com.backend.compras.saga;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.backend.compras.saga.CheckoutOrquestador.Conciliacion;

/**
 * Lo que hace el barrendero con una compra que se quedó sin confirmar.
 *
 * <p>El caso que da nombre a esta clase es el que estuvo mal: alguien paga,
 * cierra la pestaña y no vuelve. Como la confirmación llegaba solo por la URL de
 * retorno, el barrendero daba la compra por abandonada y la compensaba — pedido
 * cancelado, stock devuelto a la tienda y el cobro hecho. La regla es simple y es
 * la que se prueba aquí: **antes de cancelar, preguntar si se pagó**.
 *
 * <p>La consulta a la pasarela vive ahora en el orquestador, porque hay dos sitios
 * que tiran compras a la basura y los dos la necesitan. Lo que se comprueba aquí
 * es que el barrendero la use y respete su respuesta.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Barrendero de compras sin confirmar")
class SagaBarrenderoTest {

    @Mock
    private SagaCheckoutRepository sagas;
    @Mock
    private CheckoutOrquestador orquestador;

    private SagaBarrendero barrendero;

    private static final String REFERENCIA = "sz-42-1-1723456789000";

    @BeforeEach
    void preparar() {
        barrendero = new SagaBarrendero(sagas, orquestador);
        ReflectionTestUtils.setField(barrendero, "minutosAbandono", 25);
        ReflectionTestUtils.setField(barrendero, "maxIntentos", 5);
    }

    private SagaCheckout abandonada() {
        return SagaCheckout.builder()
                .id(1L)
                .referencia(REFERENCIA)
                .usuarioId(42L)
                .metodoPagoId(1L)
                .total(new BigDecimal("100.00"))
                .build();
    }

    @Test
    @DisplayName("si SÍ se pagó, se completa la compra y NO se compensa")
    void pagadaNoSeCompensa() {
        when(sagas.buscarAbandonadas(any())).thenReturn(List.of(abandonada()));
        when(orquestador.conciliar(any())).thenReturn(Conciliacion.COMPLETADA);

        barrendero.compensarAbandonadas();

        // Lo importante de toda esta clase: el cobro está hecho, así que la
        // compra se cierra en vez de cancelarse.
        verify(orquestador, never()).compensar(any(), anyString());
    }

    @Test
    @DisplayName("si no se pagó, se compensa como siempre")
    void noPagadaSeCompensa() {
        when(sagas.buscarAbandonadas(any())).thenReturn(List.of(abandonada()));
        when(orquestador.conciliar(any())).thenReturn(Conciliacion.SIN_PAGO);

        barrendero.compensarAbandonadas();

        verify(orquestador).compensar(any(), anyString());
    }

    @Test
    @DisplayName("se pregunta a la pasarela ANTES de compensar, no después")
    void preguntaAntesDeCompensar() {
        when(sagas.buscarAbandonadas(any())).thenReturn(List.of(abandonada()));
        when(orquestador.conciliar(any())).thenReturn(Conciliacion.SIN_PAGO);

        barrendero.compensarAbandonadas();

        var orden = org.mockito.Mockito.inOrder(orquestador);
        orden.verify(orquestador).conciliar(any());
        orden.verify(orquestador).compensar(any(), anyString());
    }

    @Test
    @DisplayName("si el pago sigue en curso NO se compensa: aún puede aprobarse")
    void pagoEnCursoNoSeCompensa() {
        when(sagas.buscarAbandonadas(any())).thenReturn(List.of(abandonada()));
        when(orquestador.conciliar(any())).thenReturn(Conciliacion.PAGO_EN_CURSO);

        barrendero.compensarAbandonadas();

        // Un efectivo nace `pending` y se aprueba cuando el comprador lo paga.
        // Cancelarlo aquí deja el cobro sin pedido al que asociarlo, y la saga
        // en un estado final del que el aviso de aprobación ya no la saca.
        verify(orquestador, never()).compensar(any(), anyString());
    }

    @Test
    @DisplayName("sin compras pendientes no se toca nada")
    void nadaQueHacer() {
        when(sagas.buscarAbandonadas(any())).thenReturn(List.of());

        barrendero.compensarAbandonadas();

        verify(orquestador, never()).conciliar(any());
    }
}
