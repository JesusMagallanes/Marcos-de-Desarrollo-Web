package com.backend.catalogo.inventario;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import com.backend.catalogo.inventario.MovimientoStock.Tipo;
import com.backend.catalogo.producto.Producto;

import lombok.RequiredArgsConstructor;

/**
 * El único sitio que cambia {@code producto.stock}: cambia el número y lo anota.
 *
 * <p>Quien llama ya tiene el producto bloqueado y la transacción abierta, así que
 * el stock y su historial se guardan juntos.
 */
@Component
@RequiredArgsConstructor
public class RegistroStock {

    /** Se publica en cada cambio; ver {@link CacheDeStock}. */
    public record StockCambiado(Long productoId) {
    }

    private final MovimientoStockRepository movimientos;
    private final ApplicationEventPublisher eventos;

    /** Las existencias con las que nace un producto recién guardado. */
    public void alta(Producto producto, Long usuarioId) {
        if (producto.getStock() > 0) {
            anotar(producto, Tipo.ALTA, producto.getStock(), "Alta del producto", null, usuarioId);
        }
    }

    void compra(Producto producto, int unidades, String referencia) {
        producto.descontarStock(unidades);
        anotar(producto, Tipo.RESERVA, -unidades, "Compra", referencia, null);
    }

    void devolucion(Producto producto, int unidades, String motivo, String referencia) {
        producto.reponerStock(unidades);
        anotar(producto, Tipo.DEVOLUCION, unidades, motivo, referencia, null);
    }

    void ajuste(Producto producto, int cantidad, String motivo, Long usuarioId) {
        if (cantidad > 0) {
            producto.reponerStock(cantidad);
        } else {
            producto.descontarStock(-cantidad);
        }
        anotar(producto, Tipo.AJUSTE, cantidad, motivo, null, usuarioId);
    }

    private void anotar(Producto producto, Tipo tipo, int cantidad, String motivo,
            String referencia, Long usuarioId) {
        movimientos.save(MovimientoStock.builder()
                .productoId(producto.getId())
                .tipo(tipo)
                .cantidad(cantidad)
                .stockResultante(producto.getStock())
                .motivo(motivo)
                .referencia(referencia)
                .usuarioId(usuarioId)
                .build());
        eventos.publishEvent(new StockCambiado(producto.getId()));
    }
}
