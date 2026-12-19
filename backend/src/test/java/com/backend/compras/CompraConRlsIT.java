package com.backend.compras;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;

import com.backend.catalogo.ComprasDelCliente;
import com.backend.catalogo.inventario.ExpiracionReservas;
import com.backend.catalogo.producto.dto.ProductoDtos.AjusteStock;
import com.backend.compras.carrito.CarritoService;
import com.backend.compras.carrito.dto.CarritoDtos.AgregarItemRequest;
import com.backend.compras.saga.CheckoutOrquestador;
import com.backend.shared.error.ConflictoException;
import com.backend.shared.error.ServicioNoDisponibleException;

/** La compra entera con Row Level Security activo. Ver {@link PruebaConRls}. */
@EnabledIf(
        value = "com.backend.Docker#disponible",
        disabledReason = "Docker no está disponible: se omiten las pruebas de integración")
@DisplayName("Comprar con RLS activo")
class CompraConRlsIT extends PruebaConRls {

    @Autowired
    private CatalogoInterno catalogo;
    @Autowired
    private ExpiracionReservas expiracion;
    @Autowired
    private CheckoutOrquestador checkout;
    @Autowired
    private CarritoService carritos;
    @Autowired
    private ComprasDelCliente compras;

    @Test
    @DisplayName("el rol de la prueba de verdad está sujeto a RLS")
    void elRolNoSeSaltaRls() {
        entrarComo(ANA);
        assertThat(jdbc.update("UPDATE catalogo.producto SET stock = 0 WHERE id = ?", producto))
                .as("una clienta no puede tocar el stock a mano")
                .isZero();
    }

    @Test
    @DisplayName("una clienta compra contra entrega: baja el stock y la compra es solo suya")
    void compraContraEntrega() {
        entrarComo(ANA);
        carritos.agregar(ANA, new AgregarItemRequest(producto, 3));

        var respuesta = checkout.iniciar(ANA, pagarCon("contra"));

        assertThat(respuesta.pedidoId()).isNotNull();
        assertThat(stock()).isEqualTo(7);
        assertThat(carritos.ver(ANA).items()).isEmpty();
        assertThat(compras.pedidosDe(ANA).orElseThrow().pedidos())
                .hasSize(1)
                .allSatisfy(p -> assertThat(p.get("estado")).isEqualTo("CONFIRMADO"));

        // Aunque el código se equivocara y preguntara por Ana, Luis no la ve.
        entrarComo(LUIS);
        assertThat(compras.pedidosDe(ANA).orElseThrow().pedidos()).isEmpty();
    }

    @Test
    @DisplayName("si la pasarela no responde, se dice eso y el stock vuelve al momento")
    void fallaLaPasarela() {
        entrarComo(LUIS);
        carritos.agregar(LUIS, new AgregarItemRequest(producto, 3));

        // En las pruebas no hay credenciales de MercadoPago: crear la preferencia
        // falla con el stock ya reservado, que es el caso que importa.
        assertThatThrownBy(() -> checkout.iniciar(LUIS, pagarCon("mercado")))
                .isInstanceOf(ServicioNoDisponibleException.class);

        assertThat(stock()).isEqualTo(10);
    }

    @Test
    @DisplayName("sin existencias suficientes no se descuenta nada")
    void sinStock() {
        entrarComo(ANA);

        assertThatThrownBy(() -> catalogo.reservarStock("rls-sin-stock-" + producto,
                List.of(new AjusteStock(producto, 11))))
                .isInstanceOf(ConflictoException.class)
                .hasMessageContaining("quedan 10");

        assertThat(stock()).isEqualTo(10);
    }

    @Test
    @DisplayName("una reserva abandonada caduca y devuelve el stock")
    void laReservaCaducadaDevuelveElStock() {
        String referencia = "rls-caducada-" + producto;
        entrarComo(ANA);
        catalogo.reservarStock(referencia, List.of(new AjusteStock(producto, 4)));
        assertThat(stock()).isEqualTo(6);

        caducar(referencia);
        // El planificador corre sin nadie identificado.
        SecurityContextHolder.clearContext();
        expiracion.expirar();

        assertThat(estadoReserva(referencia)).isEqualTo("EXPIRADA");
        assertThat(stock()).as("las unidades vuelven a estar a la venta").isEqualTo(10);
    }
}
