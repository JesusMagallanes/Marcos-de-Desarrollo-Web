package com.backend.compras;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;

import com.backend.catalogo.inventario.ExpiracionReservas;
import com.backend.catalogo.inventario.GestionInventario;
import com.backend.catalogo.inventario.MovimientoStock.Tipo;
import com.backend.catalogo.inventario.dto.InventarioDtos.MovimientoResponse;
import com.backend.catalogo.inventario.dto.InventarioDtos.Situacion;
import com.backend.catalogo.producto.ProductoService;
import com.backend.catalogo.producto.dto.ProductoDtos.AjusteStock;
import com.backend.catalogo.producto.dto.ProductoDtos.ProductoRequest;
import com.backend.compras.carrito.CarritoService;
import com.backend.compras.carrito.dto.CarritoDtos.AgregarItemRequest;
import com.backend.compras.pedido.EstadoPedido;
import com.backend.compras.pedido.PedidoService;
import com.backend.compras.saga.CheckoutOrquestador;
import com.backend.shared.error.ConflictoException;
import com.backend.shared.error.RecursoNoEncontradoException;

/** El historial de movimientos y lo que el personal hace con el stock. */
@EnabledIf(
        value = "com.backend.Docker#disponible",
        disabledReason = "Docker no está disponible: se omiten las pruebas de integración")
@DisplayName("Gestión del inventario")
class GestionInventarioIT extends PruebaConRls {

    private static final Long ADMIN = 1L;

    @Autowired
    private GestionInventario gestion;
    @Autowired
    private ProductoService catalogo;
    @Autowired
    private CatalogoInterno inventario;
    @Autowired
    private ExpiracionReservas expiracion;
    @Autowired
    private CheckoutOrquestador checkout;
    @Autowired
    private CarritoService carritos;
    @Autowired
    private PedidoService pedidos;

    private ProductoRequest ficha(int stock) {
        return new ProductoRequest("Ratón de prueba", "Prueba", null, new BigDecimal("50.00"),
                List.of(), stock, categorias.findAll().getFirst().getId(), null);
    }

    private void comoAdmin() {
        entrarComo(ADMIN, "ADMINISTRADOR");
    }

    private List<MovimientoResponse> historial(Long id) {
        return gestion.movimientos(id, 0, 50).content();
    }

    @Test
    @DisplayName("cada cambio queda anotado, y la suma del historial es el stock")
    void elHistorialCuadra() {
        comoAdmin();
        producto = catalogo.crear(ficha(10), ADMIN).id();
        gestion.ajustar(producto, 5, "Llegó mercadería", ADMIN);
        gestion.ajustar(producto, -2, "Rotos en almacén", ADMIN);

        entrarComo(ANA);
        carritos.agregar(ANA, new AgregarItemRequest(producto, 3));
        Long pedido = checkout.iniciar(ANA, pagarCon("contra")).pedidoId();
        inventario.reservarStock("caduca-" + producto, List.of(new AjusteStock(producto, 1)));
        caducar("caduca-" + producto);
        expiracion.expirar();

        comoAdmin();
        pedidos.cambiarEstado(pedido, EstadoPedido.CANCELADO);

        List<MovimientoResponse> movimientos = historial(producto);
        // Lo último, primero.
        assertThat(movimientos).extracting(MovimientoResponse::tipo).containsExactly(
                Tipo.DEVOLUCION, Tipo.DEVOLUCION, Tipo.RESERVA, Tipo.RESERVA,
                Tipo.AJUSTE, Tipo.AJUSTE, Tipo.ALTA);
        assertThat(movimientos).extracting(MovimientoResponse::cantidad)
                .containsExactly(3, 1, -1, -3, -2, 5, 10);
        assertThat(movimientos).extracting(MovimientoResponse::stockResultante)
                .containsExactly(13, 10, 9, 10, 13, 15, 10);
        assertThat(movimientos).extracting(MovimientoResponse::motivo)
                .containsExactly("Pedido cancelado", "Reserva caducada sin pagar", "Compra", "Compra",
                        "Rotos en almacén", "Llegó mercadería", "Alta del producto");
        assertThat(movimientos.get(4).usuarioId()).isEqualTo(ADMIN);
        assertThat(stock()).isEqualTo(13);
    }

    @Test
    @DisplayName("no se puede sacar más de lo que hay")
    void ajusteSinStock() {
        comoAdmin();

        assertThatThrownBy(() -> gestion.ajustar(producto, -11, "Error", ADMIN))
                .isInstanceOf(ConflictoException.class).hasMessageContaining("10");

        assertThat(stock()).isEqualTo(10);
        assertThat(historial(producto)).isEmpty();
    }

    @Test
    @DisplayName("el historial no se puede reescribir, ni siquiera el administrador")
    void elHistorialNoSeToca() {
        comoAdmin();
        gestion.ajustar(producto, 1, "Conteo", ADMIN);

        assertThat(jdbc.update("UPDATE catalogo.movimiento_stock SET cantidad = 99")).isZero();
        assertThat(jdbc.update("DELETE FROM catalogo.movimiento_stock")).isZero();
        assertThat(historial(producto)).hasSize(1);
    }

    @Test
    @DisplayName("el panel separa lo agotado, lo que está bajo mínimos y lo apartado")
    void situacionDelInventario() {
        comoAdmin();
        gestion.fijarMinimo(producto, 8);
        assertThat(gestion.listar("", Situacion.BAJO, 0, 100).content())
                .noneMatch(i -> i.productoId().equals(producto));

        inventario.reservarStock("aparta-" + producto, List.of(new AjusteStock(producto, 4)));

        assertThat(gestion.listar("teclado rls", Situacion.BAJO, 0, 100).content())
                .filteredOn(i -> i.productoId().equals(producto)).singleElement().satisfies(i -> {
                    assertThat(i.stock()).isEqualTo(6);
                    assertThat(i.reservado()).isEqualTo(4);
                    assertThat(i.stockMinimo()).isEqualTo(8);
                    assertThat(i.situacion()).isEqualTo(Situacion.BAJO);
                });

        long agotadosAntes = gestion.resumen().agotados();
        gestion.ajustar(producto, -6, "Conteo", ADMIN);
        assertThat(gestion.resumen().agotados()).isEqualTo(agotadosAntes + 1);
        assertThat(gestion.listar("", Situacion.AGOTADO, 0, 100).content())
                .anyMatch(i -> i.productoId().equals(producto));
    }

    @Test
    @DisplayName("un colaborador ajusta lo suyo sin volver a revisión, y no toca lo de otro")
    void colaborador() {
        comoDueno("UPDATE catalogo.producto SET propietario_id = " + LUIS + " WHERE id = " + producto);

        entrarComo(LUIS, "COLABORADOR");
        gestion.ajustarPropio(producto, 5, "Repuse", LUIS);
        assertThat(stock()).isEqualTo(15);
        assertThat(jdbc.queryForObject("SELECT estado_moderacion FROM catalogo.producto WHERE id = ?",
                String.class, producto)).isEqualTo("APROBADO");
        assertThat(gestion.movimientosPropios(producto, LUIS, 0, 50).content()).hasSize(1);

        entrarComo(ANA, "COLABORADOR");
        assertThatThrownBy(() -> gestion.ajustarPropio(producto, 5, "Ajeno", ANA))
                .isInstanceOf(RecursoNoEncontradoException.class);
        assertThatThrownBy(() -> gestion.movimientosPropios(producto, ANA, 0, 50))
                .isInstanceOf(RecursoNoEncontradoException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM catalogo.movimiento_stock WHERE producto_id = ?",
                Long.class, producto)).as("ni RLS se lo enseña").isZero();
    }

    @Test
    @DisplayName("un producto que nunca se vendió se borra con su historial; uno vendido, no")
    void borrarProducto() {
        comoAdmin();
        Long nuevo = catalogo.crear(ficha(3), ADMIN).id();
        catalogo.eliminar(nuevo);
        assertThat(productos.existsById(nuevo)).isFalse();

        inventario.reservarStock("vendido-" + producto, List.of(new AjusteStock(producto, 1)));
        assertThatThrownBy(() -> catalogo.eliminar(producto))
                .isInstanceOf(ConflictoException.class).hasMessageContaining("ventas");
        assertThat(productos.existsById(producto)).isTrue();
    }
}
