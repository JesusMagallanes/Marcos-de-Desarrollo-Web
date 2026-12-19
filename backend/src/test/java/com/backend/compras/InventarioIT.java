package com.backend.compras;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;

import com.backend.catalogo.inventario.ExpiracionReservas;
import com.backend.catalogo.producto.ProductoService;
import com.backend.catalogo.producto.dto.ProductoDtos.AjusteStock;
import com.backend.catalogo.producto.dto.ProductoDtos.ProductoRequest;
import com.backend.compras.carrito.CarritoService;
import com.backend.compras.carrito.dto.CarritoDtos.AgregarItemRequest;
import com.backend.compras.pedido.EstadoPedido;
import com.backend.compras.pedido.PedidoService;
import com.backend.compras.saga.CheckoutOrquestador;
import com.backend.shared.error.ConflictoException;

/** Que el stock cuadre pase lo que pase: cancelaciones, fallos a medias y compras a la vez. */
@EnabledIf(
        value = "com.backend.Docker#disponible",
        disabledReason = "Docker no está disponible: se omiten las pruebas de integración")
@DisplayName("Inventario")
class InventarioIT extends PruebaConRls {

    private static final Long ADMIN = 1L;

    @Autowired
    private CatalogoInterno catalogo;
    @Autowired
    private ExpiracionReservas expiracion;
    @Autowired
    private CheckoutOrquestador checkout;
    @Autowired
    private CarritoService carritos;
    @Autowired
    private PedidoService pedidos;
    @Autowired
    private ProductoService catalogoProductos;

    private Long comprarContraEntrega(int unidades) {
        entrarComo(ANA);
        carritos.agregar(ANA, new AgregarItemRequest(producto, unidades));
        return checkout.iniciar(ANA, pagarCon("contra")).pedidoId();
    }

    private String referencia(String nombre) {
        return nombre + "-" + System.nanoTime();
    }

    private List<AjusteStock> unidades(int cantidad) {
        return List.of(new AjusteStock(producto, cantidad));
    }

    /** Lanza las tareas a la vez y devuelve los fallos que hubo. */
    private List<Throwable> aLaVez(List<Callable<Void>> tareas) throws Exception {
        CyclicBarrier salida = new CyclicBarrier(tareas.size());
        try (ExecutorService hilos = Executors.newFixedThreadPool(tareas.size())) {
            List<Future<Throwable>> resultados = tareas.stream().map(t -> hilos.submit(() -> {
                salida.await(10, TimeUnit.SECONDS);
                try {
                    t.call();
                    return (Throwable) null;
                } catch (Exception ex) {
                    return ex;
                }
            })).toList();
            List<Throwable> fallos = new java.util.ArrayList<>();
            for (Future<Throwable> r : resultados) {
                Throwable fallo = r.get(30, TimeUnit.SECONDS);
                if (fallo != null) {
                    fallos.add(fallo);
                }
            }
            return fallos;
        }
    }

    /* ── Pedidos ── */

    @Test
    @DisplayName("cancelar un pedido devuelve sus unidades a la venta, una sola vez")
    void cancelarDevuelveElStock() {
        Long pedido = comprarContraEntrega(3);
        assertThat(stock()).isEqualTo(7);

        entrarComo(ADMIN, "ADMINISTRADOR");
        pedidos.cambiarEstado(pedido, EstadoPedido.CANCELADO);
        assertThat(stock()).isEqualTo(10);

        assertThatThrownBy(() -> pedidos.cambiarEstado(pedido, EstadoPedido.CANCELADO))
                .isInstanceOf(IllegalStateException.class);
        assertThat(stock()).isEqualTo(10);
    }

    @Test
    @DisplayName("avanzar un pedido no mueve el stock")
    void avanzarNoMueveElStock() {
        Long pedido = comprarContraEntrega(3);

        entrarComo(ADMIN, "ADMINISTRADOR");
        pedidos.cambiarEstado(pedido, EstadoPedido.EN_TRANSITO);

        assertThat(stock()).isEqualTo(7);
    }

    @Test
    @DisplayName("si la compra falla después de confirmar el stock, las unidades vuelven")
    void fallaDespuesDeConfirmar() {
        // El envío es el último paso: cuando falla, la reserva ya está confirmada.
        comoDueno("ALTER TABLE compras.envios ADD CONSTRAINT falla_de_prueba CHECK (false) NOT VALID");
        try {
            assertThatThrownBy(() -> comprarContraEntrega(3)).isInstanceOf(RuntimeException.class);
        } finally {
            comoDueno("ALTER TABLE compras.envios DROP CONSTRAINT falla_de_prueba");
        }

        assertThat(stock()).isEqualTo(10);
    }

    /* ── Edición ── */

    @Test
    @DisplayName("guardar la ficha de un producto no pisa lo que se vendió mientras tanto")
    void editarNoPisaLasVentas() {
        var ficha = productos.findById(producto).orElseThrow();
        // El administrador abrió el formulario con 10 en pantalla…
        var formulario = new ProductoRequest("Teclado nuevo", "Prueba", null, new BigDecimal("90.00"),
                List.of(), ficha.getStock(), ficha.getCategoria().getId(), null);
        comprarContraEntrega(3);

        entrarComo(ADMIN, "ADMINISTRADOR");
        var guardado = catalogoProductos.actualizar(producto, formulario);

        assertThat(guardado.name()).isEqualTo("Teclado nuevo");
        assertThat(stock()).isEqualTo(7);
    }

    /* ── Reservas ── */

    @Test
    @DisplayName("el mismo producto en dos líneas se suma")
    void lineasRepetidas() {
        String ref = referencia("repetidas");

        catalogo.reservarStock(ref, List.of(new AjusteStock(producto, 2), new AjusteStock(producto, 3)));

        assertThat(stock()).isEqualTo(5);
    }

    @Test
    @DisplayName("una referencia ya liberada no se puede volver a usar como si siguiera reservada")
    void referenciaLiberada() {
        String ref = referencia("liberada");
        catalogo.reservarStock(ref, unidades(2));
        catalogo.liberarReserva(ref);

        assertThatThrownBy(() -> catalogo.reservarStock(ref, unidades(2)))
                .isInstanceOf(ConflictoException.class);
        assertThat(stock()).isEqualTo(10);
    }

    @Test
    @DisplayName("si el pago llega tarde y aún quedan unidades, la venta se respeta")
    void pagoTardioConStock() {
        String ref = referencia("tardio");
        catalogo.reservarStock(ref, unidades(4));
        caducar(ref);
        expiracion.expirar();
        assertThat(stock()).isEqualTo(10);

        catalogo.confirmarReserva(ref);

        assertThat(estadoReserva(ref)).isEqualTo("CONFIRMADA");
        assertThat(stock()).isEqualTo(6);
    }

    @Test
    @DisplayName("si el pago llega tarde y ya no quedan unidades, se rechaza sin tocar nada")
    void pagoTardioSinStock() {
        String ref = referencia("tardio-sin");
        catalogo.reservarStock(ref, unidades(4));
        caducar(ref);
        expiracion.expirar();
        catalogo.reservarStock(referencia("otro"), unidades(8));

        assertThatThrownBy(() -> catalogo.confirmarReserva(ref)).isInstanceOf(ConflictoException.class);

        assertThat(estadoReserva(ref)).isEqualTo("EXPIRADA");
        assertThat(stock()).isEqualTo(2);
    }

    @Test
    @DisplayName("una reserva que no se puede devolver no bloquea a las demás")
    void unaCaducadaRotaNoBloquea() {
        Long sano = producto;
        Long roto = crearProducto(5);
        String refRota = referencia("a-rota");
        String refSana = referencia("b-sana");
        catalogo.reservarStock(refRota, List.of(new AjusteStock(roto, 1)));
        catalogo.reservarStock(refSana, List.of(new AjusteStock(sano, 4)));
        // Con el máximo de un entero, sumarle una unidad revienta de verdad.
        comoDueno("UPDATE catalogo.producto SET stock = 2147483647 WHERE id = " + roto);
        caducar(refRota);
        caducar(refSana);

        try {
            expiracion.expirar();
        } catch (RuntimeException ex) {
            // Que el barrido se queje es aceptable; que deje a los demás sin stock, no.
        } finally {
            comoDueno("DELETE FROM catalogo.reserva_stock WHERE producto_id = " + roto);
        }

        assertThat(estadoReserva(refSana)).isEqualTo("EXPIRADA");
        assertThat(stock()).isEqualTo(10);
    }

    /* ── Todo a la vez ── */

    @Test
    @DisplayName("dos compradores con los mismos productos en distinto orden no se bloquean")
    void ordenCruzado() throws Exception {
        Long otro = crearProducto(1000);
        Long uno = crearProducto(1000);
        var deUnoAOtro = List.of(new AjusteStock(uno, 1), new AjusteStock(otro, 1));
        var deOtroAUno = List.of(new AjusteStock(otro, 1), new AjusteStock(uno, 1));

        for (int i = 0; i < 25; i++) {
            assertThat(aLaVez(List.of(
                    () -> { catalogo.reservarStock(referencia("ida"), deUnoAOtro); return null; },
                    () -> { catalogo.reservarStock(referencia("vuelta"), deOtroAUno); return null; })))
                    .isEmpty();
        }

        assertThat(stockDe(uno)).isEqualTo(950);
        assertThat(stockDe(otro)).isEqualTo(950);
    }

    @Test
    @DisplayName("veinte compradores por diez unidades: se venden diez, ni una más")
    void laUltimaUnidad() throws Exception {
        List<Callable<Void>> compradores = new java.util.ArrayList<>();
        for (int i = 0; i < 20; i++) {
            String ref = referencia("cola" + i);
            compradores.add(() -> { catalogo.reservarStock(ref, unidades(1)); return null; });
        }

        assertThat(aLaVez(compradores)).hasSize(10)
                .allSatisfy(f -> assertThat(f).isInstanceOf(ConflictoException.class));
        assertThat(stock()).isZero();
    }

    @Test
    @DisplayName("liberar y caducar a la vez devuelve las unidades una sola vez")
    void liberarYCaducarALaVez() throws Exception {
        for (int i = 0; i < 25; i++) {
            String ref = referencia("doble");
            catalogo.reservarStock(ref, unidades(3));
            caducar(ref);

            aLaVez(List.of(
                    () -> { catalogo.liberarReserva(ref); return null; },
                    () -> { expiracion.expirar(); return null; }));

            assertThat(stock()).as("vuelta %d", i).isEqualTo(10);
        }
    }

    @Test
    @DisplayName("confirmar y caducar a la vez: o se vendió o volvió, nunca las dos cosas")
    void confirmarYCaducarALaVez() throws Exception {
        for (int i = 0; i < 25; i++) {
            Long id = crearProducto(10);
            String ref = referencia("carrera");
            catalogo.reservarStock(ref, List.of(new AjusteStock(id, 3)));
            caducar(ref);

            aLaVez(List.of(
                    () -> { catalogo.confirmarReserva(ref); return null; },
                    () -> { expiracion.expirar(); return null; }));

            SecurityContextHolder.clearContext();
            assertThat(stockDe(id)).as("vuelta %d, reserva %s", i, estadoReserva(ref))
                    .isEqualTo("CONFIRMADA".equals(estadoReserva(ref)) ? 7 : 10);
        }
    }
}
