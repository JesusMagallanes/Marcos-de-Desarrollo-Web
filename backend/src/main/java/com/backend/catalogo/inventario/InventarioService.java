package com.backend.catalogo.inventario;

import java.util.Collection;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.backend.catalogo.producto.Producto;
import com.backend.catalogo.producto.ProductoRepository;
import com.backend.catalogo.producto.dto.ProductoDtos.AjusteStock;
import com.backend.shared.error.ConflictoException;
import com.backend.shared.error.RecursoNoEncontradoException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Participante de la saga de compra, del lado del inventario.
 *
 * <p>Lo que mueve stock hay que llamarlo dentro de {@code ContextoRls.comoSistema}:
 * lo provoca un cliente que compra, y RLS solo deja editar productos al dueño o al
 * personal. Como esa identidad se fija al coger la conexión, {@code reservar},
 * {@code renovar}, {@code liberar} y {@code expirar} abren siempre su propia
 * transacción.
 *
 * <p><b>Orden de bloqueo:</b> primero las líneas de la reserva y después los
 * productos, siempre de menor a mayor id. Saltárselo permite que dos compras se
 * esperen la una a la otra.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class InventarioService {

    private final ReservaStockRepository reservas;
    private final ProductoRepository productos;
    private final RegistroStock registro;

    @Value("${inventario.reserva.minutos:20}")
    private int minutosReserva;

    /**
     * Aparta stock. El descuento sobre `producto.stock` es inmediato: así el catálogo
     * nunca muestra como disponible algo ya comprometido.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void reservar(String referencia, List<AjusteStock> lineas) {
        List<ReservaStock> previas = reservas.bloquearPorReferencia(referencia);
        if (!previas.isEmpty()) {
            if (!previas.stream().allMatch(ReservaStock::retieneStock)) {
                throw new ConflictoException("Esta compra ya se canceló. Vuelve a intentarlo.");
            }
            log.debug("Reserva {} ya existía; no se repite el descuento", referencia);
            return;
        }

        Instant caducidad = nuevaCaducidad();

        // Ordenado por producto (ver el orden de bloqueo) y sumando repetidos.
        Map<Long, Integer> porProducto = lineas.stream().collect(Collectors.toMap(
                AjusteStock::productoId, AjusteStock::cantidad, Math::addExact, TreeMap::new));

        porProducto.forEach((productoId, cantidad) -> {
            retirar(productoId, cantidad, referencia);
            reservas.save(ReservaStock.builder()
                    .referencia(referencia)
                    .productoId(productoId)
                    .cantidad(cantidad)
                    .estado(ReservaStock.Estado.ACTIVA)
                    .expiraEn(caducidad)
                    .build());
        });

        log.info("Reserva {} creada con {} líneas, caduca a las {}",
                referencia, porProducto.size(), caducidad);
    }

    /**
     * Prepara la reserva para confirmarse: alarga su plazo y, si había caducado,
     * vuelve a apartar las unidades.
     *
     * <p>Un pago en efectivo puede aprobarse horas después de iniciar la compra. La
     * reserva ya había caducado y la venta se tiraba con el cobro hecho, aunque
     * siguiera habiendo unidades de sobra.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void renovar(String referencia) {
        Instant caducidad = nuevaCaducidad();

        for (ReservaStock reserva : exigirReserva(referencia)) {
            switch (reserva.getEstado()) {
                case LIBERADA -> throw new ConflictoException(
                        "La reserva de stock se canceló. Vuelve a intentar la compra.");
                case EXPIRADA -> {
                    retirar(reserva.getProductoId(), reserva.getCantidad(), referencia);
                    reserva.setEstado(ReservaStock.Estado.ACTIVA);
                    reserva.setExpiraEn(caducidad);
                    log.info("La reserva {} había caducado; se vuelve a apartar", referencia);
                }
                case ACTIVA -> reserva.setExpiraEn(caducidad);
                case CONFIRMADA -> { /* ya es una venta */ }
            }
        }
    }

    /**
     * La compra es firme: la reserva pasa a definitiva.
     *
     * <p>Se une a la transacción de quien llama, a propósito: el stock, el pedido y
     * el envío se confirman juntos o no se confirma ninguno. No mueve unidades, así
     * que no le hace falta el contexto de sistema.
     */
    @Transactional
    public void confirmar(String referencia) {
        for (ReservaStock reserva : exigirReserva(referencia)) {
            if (!reserva.retieneStock()) {
                // Las unidades ya volvieron a la venta: confirmar descuadraría el stock.
                throw new ConflictoException(
                        "La reserva de stock expiró. Vuelve a intentar la compra.");
            }
            reserva.setEstado(ReservaStock.Estado.CONFIRMADA);
        }
        log.info("Reserva {} confirmada", referencia);
    }

    /**
     * Compensación: devuelve lo apartado. Una venta ya confirmada no se toca; para
     * eso está {@link #anular}.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void liberar(String referencia) {
        devolver(referencia, ReservaStock::estaActiva, ReservaStock.Estado.LIBERADA,
                "Compra no completada");
    }

    /**
     * Se cancela el pedido: devuelve sus unidades, aunque la venta fuera firme.
     *
     * <p>Se une a la transacción que cancela el pedido, que tiene que haberse abierto
     * como sistema. Así no puede quedar un pedido cancelado sin devolver su stock.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void anular(String referencia) {
        devolver(referencia, ReservaStock::retieneStock, ReservaStock.Estado.LIBERADA,
                "Pedido cancelado");
    }

    /** Se cancela solo la parte de una tienda: vuelven esos productos y no los demás. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void anular(String referencia, Collection<Long> productoIds) {
        devolver(referencia, r -> r.retieneStock() && productoIds.contains(r.getProductoId()),
                ReservaStock.Estado.LIBERADA, "Envío cancelado");
    }

    public List<String> referenciasCaducadas() {
        return reservas.referenciasCaducadas(Instant.now());
    }

    /** Devuelve lo que se apartó y no se pagó a tiempo. Lo llama {@link ExpiracionReservas}. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void expirar(String referencia) {
        // Se vuelve a mirar la caducidad con la fila bloqueada: desde que se hizo la
        // lista pudo confirmarse o renovarse.
        Instant ahora = Instant.now();
        devolver(referencia, r -> r.caducoAntesDe(ahora), ReservaStock.Estado.EXPIRADA,
                "Reserva caducada sin pagar");
    }

    private void devolver(String referencia, Predicate<ReservaStock> cuales,
            ReservaStock.Estado estadoFinal, String motivo) {
        List<ReservaStock> lineas = reservas.bloquearPorReferencia(referencia).stream()
                .filter(cuales).toList();

        for (ReservaStock reserva : lineas) {
            productos.buscarParaActualizarStock(reserva.getProductoId()).ifPresentOrElse(
                    producto -> registro.devolucion(producto, reserva.getCantidad(), motivo, referencia),
                    () -> log.warn("El producto {} de la reserva {} ya no existe; stock no repuesto",
                            reserva.getProductoId(), referencia));
            reserva.setEstado(estadoFinal);
        }

        if (!lineas.isEmpty()) {
            log.info("Reserva {} {}: {} líneas devueltas", referencia, estadoFinal, lineas.size());
        }
    }

    /** Bloqueo pesimista: dos compras de la última unidad se hacen una detrás de otra. */
    private void retirar(Long productoId, int cantidad, String referencia) {
        Producto producto = productos.buscarParaActualizarStock(productoId)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Producto " + productoId + " no encontrado"));

        if (producto.getStock() < cantidad) {
            throw new ConflictoException("Stock insuficiente de '%s': quedan %d".formatted(
                    producto.getName(), producto.getStock()));
        }
        registro.compra(producto, cantidad, referencia);
    }

    private List<ReservaStock> exigirReserva(String referencia) {
        List<ReservaStock> lineas = reservas.bloquearPorReferencia(referencia);
        if (lineas.isEmpty()) {
            throw new RecursoNoEncontradoException("No hay reserva con referencia " + referencia);
        }
        return lineas;
    }

    private Instant nuevaCaducidad() {
        return Instant.now().plus(minutosReserva, ChronoUnit.MINUTES);
    }
}
