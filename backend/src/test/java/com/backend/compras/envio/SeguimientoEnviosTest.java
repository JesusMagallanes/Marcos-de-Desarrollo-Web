package com.backend.compras.envio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.backend.compras.CatalogoInterno;
import com.backend.compras.pedido.EstadoPedido;
import com.backend.compras.pedido.Pedido;
import com.backend.compras.pedido.PedidoRepository;
import com.backend.compras.pedido.PedidoTienda;
import com.backend.shared.error.ConflictoException;
import com.backend.shared.error.RecursoNoEncontradoException;

/** Los pasos de un envío. Con varias tiendas y RLS de verdad: {@code PedidoPorTiendaIT}. */
@ExtendWith(MockitoExtension.class)
@DisplayName("SeguimientoEnvios - cambio de estado")
class SeguimientoEnviosTest {

    @Mock
    private EnvioRepository envios;
    @Mock
    private PedidoRepository pedidos;
    @Mock
    private CatalogoInterno catalogo;

    private SeguimientoEnvios seguimiento;
    private final Pedido pedido = Pedido.builder().id(10L).estado(EstadoPedido.CONFIRMADO).build();

    @BeforeEach
    void montar() {
        seguimiento = new SeguimientoEnvios(envios, pedidos, catalogo,
                new TransactionTemplate(mock(PlatformTransactionManager.class)));
    }

    private Envio envioConEstado(EstadoEnvio estado) {
        PedidoTienda parte = PedidoTienda.builder().id(5L).tiendaNombre("SmartZone")
                .subtotal(BigDecimal.TEN).costoEnvio(BigDecimal.ONE).build();
        Envio envio = Envio.builder().id(1L).direccion("Av Lima 123").estadoEnvio(estado)
                .pedido(pedido).parte(parte).build();
        when(envios.pedidoDe(1L)).thenReturn(Optional.of(10L));
        when(envios.buscarCompleto(1L)).thenReturn(Optional.of(envio));
        return envio;
    }

    @Test
    @DisplayName("pendiente -> en tránsito mueve también el pedido")
    void pendienteAEnTransito() {
        Envio envio = envioConEstado(EstadoEnvio.PENDIENTE);
        when(envios.listarPorPedido(10L)).thenReturn(List.of(envio));

        seguimiento.cambiar(1L, EstadoEnvio.EN_TRANSITO);

        assertThat(envio.getEstadoEnvio()).isEqualTo(EstadoEnvio.EN_TRANSITO);
        assertThat(pedido.getEstado()).isEqualTo(EstadoPedido.EN_TRANSITO);
    }

    @Test
    @DisplayName("el pedido se bloquea antes de leer el envío")
    void bloqueaPrimero() {
        Envio envio = envioConEstado(EstadoEnvio.EN_TRANSITO);
        when(envios.listarPorPedido(10L)).thenReturn(List.of(envio));

        seguimiento.cambiar(1L, EstadoEnvio.ENTREGADO);

        assertThat(pedido.getEstado()).isEqualTo(EstadoPedido.ENTREGADO);
        var orden = inOrder(pedidos, envios);
        orden.verify(pedidos).bloquear(10L);
        orden.verify(envios).buscarCompleto(1L);
    }

    @Test
    @DisplayName("lo entregado no vuelve atrás ni se cancela")
    void entregadoEsFinal() {
        Envio envio = envioConEstado(EstadoEnvio.ENTREGADO);

        for (EstadoEnvio destino : EstadoEnvio.values()) {
            assertThatThrownBy(() -> seguimiento.cambiar(1L, destino))
                    .isInstanceOf(ConflictoException.class)
                    .hasMessageContaining("ENTREGADO").hasMessageContaining(destino.name());
        }
        assertThat(envio.getEstadoEnvio()).isEqualTo(EstadoEnvio.ENTREGADO);
        verify(catalogo, never()).anularReserva(any(), anyList());
    }

    @Test
    @DisplayName("envío inexistente da 404")
    void envioInexistente() {
        when(envios.pedidoDe(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> seguimiento.cambiar(99L, EstadoEnvio.EN_TRANSITO))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }
}
