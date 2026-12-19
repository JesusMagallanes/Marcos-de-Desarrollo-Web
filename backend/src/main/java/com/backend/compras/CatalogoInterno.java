package com.backend.compras;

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
 * <p>Cada movimiento se confirma en su propia transacción (ver
 * {@link InventarioService}): la saga decide después si lo da por bueno o lo
 * compensa.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CatalogoInterno {

    private final ProductoService productos;
    private final InventarioService inventario;

    /** Precios y stock vigentes. Es la fuente de verdad para calcular totales. */
    public List<LineaPrecio> precios(List<Long> productoIds) {
        return productoIds.isEmpty() ? List.of() : productos.precios(productoIds);
    }

    /** Aparta el stock. Idempotente por {@code referencia}. */
    public void reservarStock(String referencia, List<AjusteStock> lineas) {
        ContextoRls.comoSistema(() -> inventario.reservar(referencia, lineas));
    }

    /** La compra es firme: la reserva pasa a definitiva. */
    public void confirmarReserva(String referencia) {
        ContextoRls.comoSistema(() -> inventario.confirmar(referencia));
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
