package com.backend.compras.pedido;

import java.util.Map;
import java.util.HashMap;
import java.time.Instant;
import com.backend.compras.envio.SeguimientoEnvios;
import com.backend.compras.carrito.dto.CarritoDtos.GrupoTienda;
import java.util.List;
import java.util.function.Supplier;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.backend.compras.CatalogoInterno;
import com.backend.compras.carrito.dto.CarritoDtos.CarritoResponse;
import com.backend.compras.carrito.dto.CarritoDtos.ItemResponse;
import com.backend.compras.envio.EnvioRepository;
import com.backend.compras.metodopago.MetodoPago;
import com.backend.compras.metodopago.MetodoPagoRepository;
import com.backend.compras.pedido.dto.PedidoDtos.PedidoResponse;
import com.backend.shared.error.ConflictoException;
import com.backend.shared.error.RecursoNoEncontradoException;
import com.backend.shared.security.UsuarioAutenticado;
import com.backend.shared.seguridad.ContextoRls;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@Slf4j
public class PedidoService {

    private final PedidoRepository pedidoRepositorio;
    private final MetodoPagoRepository metodoPagoRepositorio;
    private final EnvioRepository envioRepositorio;
    private final CatalogoInterno catalogo;
    private final TransactionTemplate transaccion;
    private final SeguimientoEnvios seguimiento;

    /**
     * «Mis compras»: lo que este usuario compró, no todo lo que empezó.
     *
     * <p>Un checkout abandonado deja un pedido PENDIENTE, y la saga lo cancela
     * al no llegar el pago. Ninguno de los dos es una compra, y verlos en esta
     * lista es lo que hacía que el comprador no supiera qué había pagado.
     *
     * <p>Un contra entrega —CONFIRMADO— sí sale desde el primer momento aunque
     * no se haya cobrado: el pedido existe y va de camino. Por eso la lista se
     * pide con EN_MIS_COMPRAS y no con COMPRADOS, que es el conjunto más
     * estrecho que decide quién puede valorar.
     */
    public List<PedidoResponse> misCompras(Long usuarioId) {
        return pedidoRepositorio.listarComprasDeUsuario(usuarioId, EstadoPedido.EN_MIS_COMPRAS)
                .stream().map(PedidoResponse::desde).toList();
    }

    public List<PedidoResponse> listar(EstadoPedido estado) {
        List<Pedido> pedidos = estado == null
                ? pedidoRepositorio.listarTodos()
                : pedidoRepositorio.listarPorEstado(estado);
        return pedidos.stream().map(PedidoResponse::desde).toList();
    }

    /** Un cliente solo ve sus pedidos; el staff ve cualquiera. */
    public PedidoResponse obtener(Long id, UsuarioAutenticado usuario) {
        Pedido pedido = pedidoRepositorio.buscarConDetalles(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Pedido " + id + " no encontrado"));

        // A01: se responde 404 y no 403 para no confirmar que el pedido existe.
        if (!usuario.esStaff() && !pedido.getUsuarioId().equals(usuario.id())) {
            throw new RecursoNoEncontradoException("Pedido " + id + " no encontrado");
        }
        return PedidoResponse.desde(pedido);
    }

    /**
     * Crea el pedido en estado PENDIENTE como paso 2 de la saga de compra.
     *
     * <p>El resumen del carrito llega ya calculado y NO se vuelve a construir
     * aquí. Antes se recalculaba, lo que significaba una segunda llamada a
     * catálogo y, sobre todo, una segunda foto de los precios: si algo cambiaba
     * entre las dos, las líneas del pedido dejaban de cuadrar con el importe que
     * se estaba cobrando. Las dos cosas salen ahora de la misma lectura.
     */
    @Transactional
    public Pedido crearDesdeCarrito(Long usuarioId, Long metodoPagoId, String referencia,
            CarritoResponse resumen) {

        if (resumen.items().isEmpty()) {
            throw new ConflictoException("Tu carrito está vacío");
        }

        MetodoPago metodoPago = metodoPagoRepositorio.findById(metodoPagoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Método de pago no encontrado"));

        Pedido pedido = Pedido.builder()
                .usuarioId(usuarioId)
                .metodoPago(metodoPago)
                .estado(EstadoPedido.PENDIENTE)
                .referenciaSaga(referencia)
                .subtotal(resumen.subtotal())
                .costoEnvio(resumen.costoEnvio())
                .total(resumen.total())
                .build();

        Instant ahora = Instant.now();
        pedido.setCreadoEn(ahora);
        Map<Long, PedidoTienda> partes = new HashMap<>();
        for (GrupoTienda grupo : resumen.tiendas()) {
            PedidoTienda parte = PedidoTienda.builder()
                    .propietarioId(grupo.propietarioId())
                    .tiendaNombre(grupo.tienda())
                    .subtotal(grupo.subtotal())
                    .costoEnvio(grupo.costoEnvio())
                    .contraEntrega(!metodoPago.esMercadoPago())
                    .creadoEn(ahora)
                    .build();
            pedido.agregarParte(parte);
            partes.put(grupo.propietarioId(), parte);
        }

        // Los precios ya vienen resueltos por la saga; se copian a la línea de
        // pedido para que el histórico no dependa de catálogo.
        for (ItemResponse item : resumen.items()) {
            DetallePedido detalle = DetallePedido.builder()
                    .productoId(item.productId())
                    .productoNombre(item.nombre())
                    .productoImagen(item.image())
                    .cantidad(item.cantidad())
                    .precioUnitario(item.precio())
                    .build();
            detalle.calcularTotal();
            pedido.agregarDetalle(partes.get(item.propietarioId()), detalle);
        }

        Pedido guardado = pedidoRepositorio.save(pedido);
        log.info("Pedido {} creado (PENDIENTE) para el usuario {} por {}",
                guardado.getId(), usuarioId, resumen.total());
        return guardado;
    }

    /** Cambio manual desde el panel: el pedido y todos sus envíos a la vez. */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PedidoResponse cambiarEstado(Long id, EstadoPedido nuevoEstado) {
        return seguimiento.cambiarPedido(id, nuevoEstado);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void eliminar(Long id) {
        comoSistema(() -> {
            Pedido pedido = pedidoRepositorio.findById(id)
                    .orElseThrow(() -> new RecursoNoEncontradoException("Pedido " + id + " no encontrado"));

            // No permitir borrar si tiene envío asociado: ON DELETE CASCADE lo
            // borraría silenciosamente y se perdería el seguimiento del reparto.
            if (envioRepositorio.existsByPedidoId(id)) {
                throw new ConflictoException(
                        "No se puede eliminar el pedido porque tiene un envío asociado");
            }

            if (pedido.getEstado() != EstadoPedido.ENTREGADO) {
                devolverStock(pedido);
            }
            pedidoRepositorio.delete(pedido);
            return null;
        });
    }

    /**
     * Abre la transacción ya como sistema, que es lo que deja mover el stock. Quién
     * puede hacerlo lo decide el permiso del controlador.
     */
    private <T> T comoSistema(Supplier<T> accion) {
        return ContextoRls.comoSistema(() -> transaccion.execute(estado -> accion.get()));
    }

    private void devolverStock(Pedido pedido) {
        // Los pedidos anteriores a la saga no apuntan a ninguna reserva.
        if (pedido.getReferenciaSaga() != null) {
            catalogo.anularReserva(pedido.getReferenciaSaga());
        }
    }

    /** ¿Este usuario compró este producto? Ver PedidoRepository.comproElProducto. */
    public boolean comproElProducto(Long usuarioId, Long productoId) {
        return pedidoRepositorio.comproElProducto(usuarioId, productoId, EstadoPedido.COMPRADOS);
    }
}
