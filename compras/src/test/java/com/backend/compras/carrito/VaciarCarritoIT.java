package com.backend.compras.carrito;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.backend.compras.PruebaIntegracion;

/**
 * Vaciar el carrito dentro de la transacción del checkout.
 *
 * <p>Es lo que hace el último paso de una compra contra entrega: el carrito ya
 * se leyó con sus líneas (de ahí salen las del pedido) y después se vacía. El
 * borrado masivo quitaba las filas, pero las líneas seguían en memoria y la
 * colección tiene {@code orphanRemoval}: al confirmar, Hibernate intentaba
 * borrarlas otra vez, no encontraba ninguna fila y abortaba la transacción
 * entera. La compra se deshacía con un 409 y ningún pedido contra entrega
 * llegaba a guardarse.
 */
@EnabledIf(
        value = "com.backend.compras.Docker#disponible",
        disabledReason = "Docker no está disponible: se omiten las pruebas de integración")
@DisplayName("Vaciar el carrito")
class VaciarCarritoIT extends PruebaIntegracion {

    private static final Long USUARIO = 9_001L;

    @Autowired
    private CarritoService servicio;
    @Autowired
    private CarritoRepository carritos;
    @Autowired
    private CarritoItemRepository items;
    @Autowired
    private PlatformTransactionManager transacciones;

    private TransactionTemplate enTransaccion;

    @BeforeEach
    void preparar() {
        enTransaccion = new TransactionTemplate(transacciones);
        enTransaccion.executeWithoutResult(estado -> {
            carritos.findByUsuarioId(USUARIO).ifPresent(carritos::delete);
            Carrito carrito = Carrito.builder().usuarioId(USUARIO).build();
            carrito.agregar(CarritoItem.builder().productoId(300L).cantidad(2).build());
            carrito.agregar(CarritoItem.builder().productoId(301L).cantidad(1).build());
            carritos.save(carrito);
        });
    }

    @Test
    @DisplayName("con las líneas ya cargadas en la transacción, vacía y confirma sin conflicto")
    void vaciarConLineasCargadas() {
        assertThatCode(() -> enTransaccion.executeWithoutResult(estado -> {
            // Como el checkout: lee el carrito con sus líneas antes de vaciarlo.
            Carrito carrito = carritos.findByUsuarioId(USUARIO).orElseThrow();
            assertThat(carrito.getItems()).hasSize(2);

            servicio.vaciar(USUARIO);
        })).doesNotThrowAnyException();

        Long carritoId = enTransaccion.execute(estado -> carritos.findByUsuarioId(USUARIO).orElseThrow().getId());
        assertThat(items.findAll())
                .as("las líneas se borraron de verdad")
                .noneMatch(i -> i.getCarrito().getId().equals(carritoId));
    }
}
