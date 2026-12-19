package com.backend.catalogo.inventario;

import static com.backend.catalogo.inventario.dto.InventarioDtos.STOCK_MAXIMO;

import java.util.function.Function;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.backend.catalogo.inventario.dto.InventarioDtos.ItemInventario;
import com.backend.catalogo.inventario.dto.InventarioDtos.MovimientoResponse;
import com.backend.catalogo.inventario.dto.InventarioDtos.ResumenInventario;
import com.backend.catalogo.inventario.dto.InventarioDtos.Situacion;
import com.backend.catalogo.producto.Producto;
import com.backend.catalogo.producto.ProductoRepository;
import com.backend.catalogo.producto.dto.ProductoDtos.PaginaResponse;
import com.backend.shared.error.ConflictoException;
import com.backend.shared.error.RecursoNoEncontradoException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Lo que una persona hace con el stock: verlo, ajustarlo y consultar su historial.
 *
 * <p>A diferencia de {@link InventarioService}, corre con la identidad de quien lo
 * pide: es RLS quien decide qué productos alcanza.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@Slf4j
public class GestionInventario {

    private final ProductoRepository productos;
    private final ReservaStockRepository reservas;
    private final MovimientoStockRepository movimientos;
    private final RegistroStock registro;

    /** Lo que menos tiene, primero. {@code situacion} nula es todo. */
    public PaginaResponse<ItemInventario> listar(String texto, Situacion situacion, int pagina, int tamano) {
        return aPagina(productos.listarInventario(texto == null ? "" : texto.trim(),
                situacion == null ? "TODO" : situacion.name(), PageRequest.of(pagina, tamano)),
                Function.identity());
    }

    public ResumenInventario resumen() {
        return productos.resumenInventario();
    }

    /* ── Personal de la tienda ── */

    @Transactional
    public ItemInventario ajustar(Long productoId, int cantidad, String motivo, Long usuarioId) {
        return ajustar(bloquear(productoId), cantidad, motivo, usuarioId);
    }

    @Transactional
    public ItemInventario fijarMinimo(Long productoId, int minimo) {
        Producto producto = bloquear(productoId);
        producto.setStockMinimo(minimo);
        return item(producto);
    }

    public PaginaResponse<MovimientoResponse> movimientos(Long productoId, int pagina, int tamano) {
        return aPagina(movimientos.findByProductoIdOrderByIdDesc(productoId, PageRequest.of(pagina, tamano)),
                MovimientoResponse::desde);
    }

    /* ── Colaborador: solo lo suyo. No vuelve a moderación, porque la ficha no cambia ── */

    @Transactional
    public ItemInventario ajustarPropio(Long productoId, int cantidad, String motivo, Long propietarioId) {
        Producto producto = bloquear(productoId);
        exigirPropio(producto, propietarioId);
        return ajustar(producto, cantidad, motivo, propietarioId);
    }

    public PaginaResponse<MovimientoResponse> movimientosPropios(Long productoId, Long propietarioId,
            int pagina, int tamano) {
        exigirPropio(productos.findById(productoId).orElseThrow(() -> noEncontrado(productoId)),
                propietarioId);
        return aPagina(movimientos.findByProductoIdOrderByIdDesc(productoId, PageRequest.of(pagina, tamano)),
                MovimientoResponse::sinComprador);
    }

    private ItemInventario ajustar(Producto producto, int cantidad, String motivo, Long usuarioId) {
        if (cantidad == 0) {
            throw new ConflictoException("El ajuste no puede ser de cero unidades");
        }
        long resultado = (long) producto.getStock() + cantidad;
        if (resultado < 0) {
            throw new ConflictoException("No se pueden retirar %d unidades de '%s': quedan %d".formatted(
                    -cantidad, producto.getName(), producto.getStock()));
        }
        if (resultado > STOCK_MAXIMO) {
            throw new ConflictoException("El stock no puede pasar de %d unidades".formatted(STOCK_MAXIMO));
        }

        registro.ajuste(producto, cantidad, motivo, usuarioId);
        log.info("Stock del producto {} ajustado en {} por el usuario {}: {}",
                producto.getId(), cantidad, usuarioId, producto.getStock());
        return item(producto);
    }

    private Producto bloquear(Long productoId) {
        return productos.buscarParaActualizarStock(productoId).orElseThrow(() -> noEncontrado(productoId));
    }

    private void exigirPropio(Producto producto, Long propietarioId) {
        // 404 y no 403: no se confirma que el producto de otro existe.
        if (!producto.perteneceA(propietarioId)) {
            throw noEncontrado(producto.getId());
        }
    }

    private RecursoNoEncontradoException noEncontrado(Long productoId) {
        return new RecursoNoEncontradoException("Producto " + productoId + " no encontrado");
    }

    private ItemInventario item(Producto p) {
        return new ItemInventario(p.getId(), p.getName(), p.getImageUrl(), p.getStock(),
                reservas.unidadesApartadas(p.getId()), p.getStockMinimo());
    }

    private <E, R> PaginaResponse<R> aPagina(Page<E> pagina, Function<E, R> conversion) {
        return new PaginaResponse<>(pagina.getContent().stream().map(conversion).toList(),
                pagina.getNumber(), pagina.getSize(), pagina.getTotalElements(), pagina.getTotalPages());
    }
}
