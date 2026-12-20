package com.backend.compras;

import java.math.BigDecimal;
import com.backend.catalogo.tienda.TiendaService;
import com.backend.catalogo.afiliada.TiendaAfiliadaRepository;
import java.util.List;

import org.springframework.stereotype.Component;

import com.backend.catalogo.inventario.InventarioService;
import com.backend.catalogo.producto.ProductoService;
import com.backend.catalogo.producto.dto.ProductoDtos.AjusteStock;
import com.backend.catalogo.producto.dto.ProductoDtos.LineaPrecio;
import com.backend.shared.seguridad.ContextoRls;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * La única puerta de {@code compras} hacia {@code catalogo}: precios e inventario.
 *
 * <p>Los movimientos de stock se hacen <b>como sistema</b>: quien los provoca es un
 * cliente comprando, y la política de {@code producto} solo deja editar al dueño o
 * al personal. Lo que autoriza el movimiento es la reserva, no la persona. Por eso
 * no hay ningún endpoint HTTP para esto.
 *
 * <p>Apartar y liberar van en su propia transacción (ver {@link InventarioService}):
 * la saga decide después si lo da por bueno o lo compensa. Confirmar y anular, en
 * cambio, van en la de quien llama.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CatalogoInterno {

    private final ProductoService productos;
    private final InventarioService inventario;
    private final TiendaAfiliadaRepository afiliadas;
    private final TiendaService madre;

    /** Precios y stock vigentes. Es la fuente de verdad para calcular totales. */
    public List<LineaPrecio> precios(List<Long> productoIds) {
        return productoIds.isEmpty() ? List.of() : productos.precios(productoIds);
    }

    /**
     * Quién vende: nombre, página y tarifa de envío.
     *
     * @param slug       {@code null} en la tienda madre
     * @param costoEnvio {@code null} si no ha puesto tarifa y vale la de la madre
     */
    public record Vendedor(String nombre, String slug, BigDecimal costoEnvio, BigDecimal envioGratisDesde) {
    }

    /** @param propietarioId {@code null} es la tienda madre */
    public Vendedor vendedor(Long propietarioId) {
        if (propietarioId == null) {
            return new Vendedor(madre.obtener().nombre(), null, null, null);
        }
        return afiliadas.findByPropietarioId(propietarioId)
                .map(t -> new Vendedor(t.getNombre(), t.getSlug(), t.getCostoEnvio(), t.getEnvioGratisDesde()))
                // Publicó antes de que hubiera tiendas y todavía no ha creado la suya.
                .orElseGet(() -> new Vendedor("Vendedor independiente", null, null, null));
    }

    /** Aparta el stock. Idempotente por {@code referencia}. */
    public void reservarStock(String referencia, List<AjusteStock> lineas) {
        ContextoRls.comoSistema(() -> inventario.reservar(referencia, lineas));
    }

    /**
     * La compra es firme: la reserva pasa a definitiva, junto con lo que haya hecho
     * quien llama. Si la reserva había caducado y quedan unidades, las recupera.
     */
    public void confirmarReserva(String referencia) {
        ContextoRls.comoSistema(() -> inventario.renovar(referencia));
        inventario.confirmar(referencia);
    }

    /**
     * Se cancela o se borra un pedido: sus unidades vuelven a la venta. Se une a la
     * transacción de quien llama, que tiene que haberse abierto como sistema.
     */
    public void anularReserva(String referencia) {
        inventario.anular(referencia);
    }

    /** Lo mismo, solo con algunos productos: los de la tienda que no va a enviar. */
    public void anularReserva(String referencia, List<Long> productoIds) {
        inventario.anular(referencia, productoIds);
    }

    /**
     * Compensación: devuelve el stock apartado. No lanza nada, porque la red de
     * seguridad es que la reserva caduca sola.
     */
    public void liberarReserva(String referencia) {
        try {
            ContextoRls.comoSistema(() -> inventario.liberar(referencia));
        } catch (RuntimeException ex) {
            log.error("No se pudo liberar la reserva {}; caducará sola. Causa: {}",
                    referencia, ex.getMessage());
        }
    }
}
