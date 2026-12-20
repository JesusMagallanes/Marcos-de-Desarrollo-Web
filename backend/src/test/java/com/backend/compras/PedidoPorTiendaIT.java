package com.backend.compras;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;

import com.backend.catalogo.ComprasDelCliente;
import com.backend.catalogo.afiliada.TiendaAfiliadaService;
import com.backend.catalogo.afiliada.dto.TiendaAfiliadaDtos.MiTiendaRequest;
import com.backend.compras.carrito.CarritoService;
import com.backend.compras.carrito.dto.CarritoDtos.AgregarItemRequest;
import com.backend.compras.carrito.dto.CarritoDtos.CarritoResponse;
import com.backend.compras.carrito.dto.CarritoDtos.GrupoTienda;
import com.backend.compras.envio.EnvioService;
import com.backend.compras.envio.EstadoEnvio;
import com.backend.compras.envio.SeguimientoEnvios;
import com.backend.compras.envio.dto.EnvioDtos.EnvioResponse;
import com.backend.compras.pedido.EstadoPedido;
import com.backend.compras.pedido.PedidoService;
import com.backend.compras.pedido.dto.PedidoDtos.DetalleResponse;
import com.backend.compras.pedido.dto.PedidoDtos.ParteResponse;
import com.backend.compras.pedido.dto.PedidoDtos.PedidoResponse;
import com.backend.compras.saga.CheckoutOrquestador;
import com.backend.shared.error.ConflictoException;
import com.backend.shared.error.RecursoNoEncontradoException;

/**
 * Un pedido con productos de varias tiendas, con RLS activo: cada una cobra su envío,
 * ve solo su parte y la lleva por su cuenta.
 */
@EnabledIf(
        value = "com.backend.Docker#disponible",
        disabledReason = "Docker no está disponible: se omiten las pruebas de integración")
@DisplayName("Pedidos repartidos por tienda")
class PedidoPorTiendaIT extends PruebaConRls {

    private static final Long BETO = 711L;
    private static final Long CARLA = 712L;
    private static final Long ADMIN = 700L;

    @Autowired
    private TiendaAfiliadaService tiendas;
    @Autowired
    private CarritoService carritos;
    @Autowired
    private CheckoutOrquestador checkout;
    @Autowired
    private PedidoService pedidos;
    @Autowired
    private EnvioService envios;
    @Autowired
    private SeguimientoEnvios seguimiento;
    @Autowired
    private ComprasDelCliente compras;

    private Long deBeto;
    private Long deCarla;

    @BeforeEach
    void abrirTiendas() {
        comoDueno("DELETE FROM compras.envios", "DELETE FROM compras.pedido", "DELETE FROM compras.carrito",
                "DELETE FROM catalogo.tienda_afiliada");

        // Beto cobra su envío; Carla no ha puesto tarifa y le vale la de SmartZone.
        abrir(BETO, "Tecno Beto", "12.00", "150.00");
        abrir(CARLA, "Carla PC", null, null);
        deBeto = crearProducto(10, BETO);
        deCarla = crearProducto(10, CARLA);
    }

    private void abrir(Long vendedor, String nombre, String costo, String gratisDesde) {
        entrarComo(vendedor, "COLABORADOR");
        tiendas.guardar(vendedor, new MiTiendaRequest(nombre, null, null, null, null,
                importe(costo), importe(gratisDesde)));
    }

    private static BigDecimal importe(String valor) {
        return valor == null ? null : new BigDecimal(valor);
    }

    private CarritoResponse llenarCarrito() {
        entrarComo(ANA);
        carritos.agregar(ANA, new AgregarItemRequest(producto, 1));
        carritos.agregar(ANA, new AgregarItemRequest(deBeto, 1));
        return carritos.agregar(ANA, new AgregarItemRequest(deCarla, 2));
    }

    private Long comprar() {
        llenarCarrito();
        return checkout.iniciar(ANA, pagarCon("contra")).pedidoId();
    }

    private void comoMadre() {
        entrarComo(ADMIN, "ADMINISTRADOR");
    }

    private EnvioResponse ventaDe(Long vendedor) {
        entrarComo(vendedor, "COLABORADOR");
        List<EnvioResponse> ventas = envios.ventasDe(vendedor);
        assertThat(ventas).hasSize(1);
        return ventas.get(0);
    }

    private EnvioResponse envioDeLaMadre() {
        comoMadre();
        return envios.listar(null).stream().filter(e -> e.propietarioId() == null).findFirst().orElseThrow();
    }

    private void entregarComoVendedor(Long vendedor) {
        Long id = ventaDe(vendedor).id();
        seguimiento.cambiarDelVendedor(vendedor, id, EstadoEnvio.EN_TRANSITO);
        seguimiento.cambiarDelVendedor(vendedor, id, EstadoEnvio.ENTREGADO);
    }

    private EstadoPedido estadoDelPedido(Long id) {
        comoMadre();
        return pedidos.listar(null).stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow().estado();
    }

    @Test
    @DisplayName("el carrito cobra un envío por tienda, cada uno con su tarifa")
    void carritoPorTienda() {
        CarritoResponse carrito = llenarCarrito();

        assertThat(carrito.tiendas()).extracting(GrupoTienda::tienda)
                .containsExactly("SmartZone", "Tecno Beto", "Carla PC");
        // SmartZone: 100, por debajo de 200. Beto: 100, por debajo de sus 150. Carla: 200, gratis.
        assertThat(carrito.tiendas()).extracting(g -> g.costoEnvio().intValueExact())
                .containsExactly(15, 12, 0);
        assertThat(carrito.costoEnvio()).isEqualByComparingTo("27");
        assertThat(carrito.total()).isEqualByComparingTo("427");
        assertThat(carrito.envioGratisDesde()).as("con varias tiendas no hay un solo umbral").isNull();
    }

    @Test
    @DisplayName("al comprar salen un pedido, una parte por tienda y un envío por parte, y todo cuadra")
    void unaParteYUnEnvioPorTienda() {
        Long id = comprar();

        PedidoResponse pedido = pedidos.misCompras(ANA).get(0);
        assertThat(pedido.id()).isEqualTo(id);
        assertThat(pedido.partes()).extracting(ParteResponse::tienda)
                .containsExactlyInAnyOrder("SmartZone", "Tecno Beto", "Carla PC");
        assertThat(pedido.partes().stream().map(ParteResponse::subtotal).reduce(BigDecimal::add).orElseThrow())
                .isEqualByComparingTo(pedido.subtotal());
        assertThat(pedido.partes().stream().map(ParteResponse::costoEnvio).reduce(BigDecimal::add).orElseThrow())
                .isEqualByComparingTo(pedido.costoEnvio());

        assertThat(envios.misEnvios(ANA)).hasSize(3).allSatisfy(e -> {
            assertThat(e.estadoEnvio()).isEqualTo(EstadoEnvio.PENDIENTE);
            assertThat(e.articulos()).hasSize(1);
        });
    }

    @Test
    @DisplayName("cada vendedor ve solo su parte, y nada del resto del pedido")
    void cadaUnoVeLoSuyo() {
        comprar();

        EnvioResponse venta = ventaDe(BETO);
        assertThat(venta.articulos()).extracting(DetalleResponse::productoId).containsExactly(deBeto);
        assertThat(venta.receptorNombre()).isEqualTo("Ana Pérez");
        assertThat(venta.aCobrar()).as("contra entrega: lo suyo más su envío").isEqualByComparingTo("112");

        // Y aunque el código preguntara de más, la base tampoco se lo enseña.
        assertThat(contar("compras.envios")).isEqualTo(1);
        assertThat(contar("compras.detalle_pedido")).isEqualTo(1);
        assertThat(contar("compras.pedido_tienda")).isEqualTo(1);
        assertThat(contar("compras.pedido")).as("el pedido entero no es suyo").isZero();
        assertThat(jdbc.update("UPDATE compras.envios SET estado_envio = 'ENTREGADO'")).isZero();
    }

    private Integer contar(String tabla) {
        return jdbc.queryForObject("SELECT count(*) FROM " + tabla, Integer.class);
    }

    @Test
    @DisplayName("un vendedor no mueve el envío de otro, ni cancela el suyo")
    void limitesDelVendedor() {
        comprar();
        Long deLaOtra = ventaDe(CARLA).id();
        Long suyo = ventaDe(BETO).id();

        assertThatThrownBy(() -> seguimiento.cambiarDelVendedor(BETO, deLaOtra, EstadoEnvio.EN_TRANSITO))
                .isInstanceOf(RecursoNoEncontradoException.class);
        assertThatThrownBy(() -> seguimiento.cambiarDelVendedor(BETO, suyo, EstadoEnvio.CANCELADO))
                .isInstanceOf(ConflictoException.class).hasMessageContaining("SmartZone");
        assertThatThrownBy(() -> seguimiento.cambiarDelVendedor(BETO, suyo, EstadoEnvio.ENTREGADO))
                .as("antes hay que enviarlo").isInstanceOf(ConflictoException.class);
    }

    @Test
    @DisplayName("el pedido va en camino cuando sale el primer paquete y se entrega con el último")
    void estadoSegunLosEnvios() {
        Long id = comprar();

        entregarComoVendedor(BETO);
        assertThat(estadoDelPedido(id)).isEqualTo(EstadoPedido.EN_TRANSITO);
        entregarComoVendedor(CARLA);
        assertThat(estadoDelPedido(id)).isEqualTo(EstadoPedido.EN_TRANSITO);

        Long deLaMadre = envioDeLaMadre().id();
        seguimiento.cambiar(deLaMadre, EstadoEnvio.EN_TRANSITO);
        seguimiento.cambiar(deLaMadre, EstadoEnvio.ENTREGADO);
        assertThat(estadoDelPedido(id)).isEqualTo(EstadoPedido.ENTREGADO);
    }

    @Test
    @DisplayName("cancelar una parte devuelve solo su stock, y las demás siguen")
    void cancelarUnaParte() {
        Long id = comprar();
        assertThat(stockDe(deCarla)).isEqualTo(8);
        Long deCarlaEnvio = ventaDe(CARLA).id();

        comoMadre();
        EnvioResponse cancelado = seguimiento.cambiar(deCarlaEnvio, EstadoEnvio.CANCELADO);

        assertThat(cancelado.aCobrar()).isEqualByComparingTo("0");
        assertThat(stockDe(deCarla)).isEqualTo(10);
        assertThat(stockDe(deBeto)).isEqualTo(9);
        assertThat(stock()).isEqualTo(9);
        assertThat(estadoDelPedido(id)).isEqualTo(EstadoPedido.CONFIRMADO);

        // Lo cancelado no cuenta para dar el pedido por entregado.
        entregarComoVendedor(BETO);
        Long deLaMadre = envioDeLaMadre().id();
        seguimiento.cambiar(deLaMadre, EstadoEnvio.EN_TRANSITO);
        seguimiento.cambiar(deLaMadre, EstadoEnvio.ENTREGADO);
        assertThat(estadoDelPedido(id)).isEqualTo(EstadoPedido.ENTREGADO);

        entrarComo(ANA);
        assertThat(compras.comproElProducto(ANA, deBeto)).isTrue();
        assertThat(compras.comproElProducto(ANA, deCarla)).as("no lo recibió: no lo valora").isFalse();
    }

    @Test
    @DisplayName("cancelar el pedido entero cancela sus envíos y devuelve cada unidad una sola vez")
    void cancelarElPedido() {
        Long id = comprar();
        Long deCarlaEnvio = ventaDe(CARLA).id();
        comoMadre();
        seguimiento.cambiar(deCarlaEnvio, EstadoEnvio.CANCELADO);

        pedidos.cambiarEstado(id, EstadoPedido.CANCELADO);

        assertThat(envios.listar(null)).allSatisfy(
                e -> assertThat(e.estadoEnvio()).isEqualTo(EstadoEnvio.CANCELADO));
        assertThat(stockDe(deCarla)).isEqualTo(10);
        assertThat(stockDe(deBeto)).isEqualTo(10);
        assertThat(stock()).isEqualTo(10);
    }

    @Test
    @DisplayName("con una parte ya entregada no se cancela el pedido entero")
    void noSeCancelaLoEntregado() {
        Long id = comprar();
        entregarComoVendedor(BETO);

        comoMadre();
        assertThatThrownBy(() -> pedidos.cambiarEstado(id, EstadoPedido.CANCELADO))
                .isInstanceOf(ConflictoException.class).hasMessageContaining("ya se entregó");
        assertThat(stockDe(deBeto)).isEqualTo(9);
    }

    @Test
    @DisplayName("en un contra entrega solo se valora lo que ya salió, no el pedido entero")
    void valorarLoQueSalio() {
        comprar();
        entregarComoVendedor(BETO);

        entrarComo(ANA);
        assertThat(compras.comproElProducto(ANA, deBeto)).isTrue();
        assertThat(compras.comproElProducto(ANA, deCarla)).isFalse();
    }

    @Test
    @DisplayName("lo que ya no está a la venta ni se cobra ni se aparta")
    void loRetiradoNoSeAparta() {
        llenarCarrito();
        comoMadre();
        Long tiendaDeBeto = tiendas.supervisar().stream()
                .filter(t -> t.nombre().equals("Tecno Beto")).findFirst().orElseThrow().id();
        tiendas.suspender(tiendaDeBeto, "Vende artículos falsificados", "admin@t.com");

        entrarComo(ANA);
        checkout.iniciar(ANA, pagarCon("contra"));

        assertThat(pedidos.misCompras(ANA).get(0).detalles()).extracting(DetalleResponse::productoId)
                .containsExactlyInAnyOrder(producto, deCarla);
        comoMadre();
        assertThat(stockDe(deBeto)).isEqualTo(10);
    }
}
