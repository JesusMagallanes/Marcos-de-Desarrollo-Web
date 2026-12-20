package com.backend.compras.envio;

import java.util.List;
import java.util.function.Supplier;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.backend.compras.CatalogoInterno;
import com.backend.compras.envio.dto.EnvioDtos.EnvioResponse;
import com.backend.compras.pedido.DetallePedido;
import com.backend.compras.pedido.EstadoPedido;
import com.backend.compras.pedido.Pedido;
import com.backend.compras.pedido.PedidoRepository;
import com.backend.compras.pedido.dto.PedidoDtos.PedidoResponse;
import com.backend.shared.error.ConflictoException;
import com.backend.shared.error.RecursoNoEncontradoException;
import com.backend.shared.seguridad.ContextoRls;

import lombok.RequiredArgsConstructor;

/**
 * Mueve los envíos y, con ellos, el pedido: su estado sale de los de sus paquetes.
 *
 * <p>Se trabaja como sistema porque un vendedor no puede ver el pedido al que pertenece
 * su paquete, ni un empleado mover el stock. Quién puede hacer cada cosa lo deciden el
 * permiso del controlador y, para un vendedor, {@link #cambiarDelVendedor}.
 *
 * <p>Siempre se bloquea antes el pedido. Si dos tiendas entregan a la vez, la segunda
 * tiene que ver lo que hizo la primera para saber que el pedido ya está completo.
 */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class SeguimientoEnvios {

    private final EnvioRepository envios;
    private final PedidoRepository pedidos;
    private final CatalogoInterno catalogo;
    private final TransactionTemplate transaccion;

    /** La tienda madre mueve el envío de cualquiera. */
    public EnvioResponse cambiar(Long id, EstadoEnvio nuevo) {
        return comoSistema(() -> mover(buscar(id), nuevo));
    }

    /** Un vendedor mueve el suyo. El de otro responde 404, como si no existiera. */
    public EnvioResponse cambiarDelVendedor(Long vendedorId, Long id, EstadoEnvio nuevo) {
        if (nuevo == EstadoEnvio.CANCELADO) {
            throw new ConflictoException(
                    "Si no puedes enviarlo, avisa a SmartZone: es quien cancela y devuelve el dinero");
        }
        return comoSistema(() -> {
            Envio envio = buscar(id);
            if (!vendedorId.equals(envio.getParte().getPropietarioId())) {
                throw noEncontrado(id);
            }
            return mover(envio, nuevo);
        });
    }

    /** Cambia el pedido entero desde el panel, y todos sus paquetes con él. */
    public PedidoResponse cambiarPedido(Long pedidoId, EstadoPedido nuevo) {
        return comoSistema(() -> {
            Pedido pedido = pedidos.bloquear(pedidoId)
                    .orElseThrow(() -> new RecursoNoEncontradoException("Pedido " + pedidoId + " no encontrado"));
            List<Envio> paquetes = envios.listarPorPedido(pedidoId);

            if (nuevo == EstadoPedido.CANCELADO
                    && paquetes.stream().anyMatch(e -> e.getEstadoEnvio() == EstadoEnvio.ENTREGADO)) {
                throw new ConflictoException(
                        "Una parte de este pedido ya se entregó. Cancela solo los envíos que faltan.");
            }
            pedido.cambiarEstado(nuevo);

            List<Envio> vivos = paquetes.stream().filter(Envio::sigueEnCurso).toList();
            switch (nuevo) {
                case EN_TRANSITO -> vivos.stream()
                        .filter(e -> e.getEstadoEnvio() == EstadoEnvio.PENDIENTE)
                        .forEach(Envio::marcarEnTransito);
                case ENTREGADO -> vivos.forEach(Envio::marcarEntregado);
                case CANCELADO -> {
                    vivos.forEach(Envio::marcarCancelado);
                    // Los pedidos anteriores a la saga no apuntan a ninguna reserva.
                    if (pedido.getReferenciaSaga() != null) {
                        catalogo.anularReserva(pedido.getReferenciaSaga());
                    }
                }
                default -> { /* cobrado o confirmado: los paquetes siguen esperando */ }
            }
            return PedidoResponse.desde(pedido);
        });
    }

    private Envio buscar(Long id) {
        Long pedidoId = envios.pedidoDe(id).orElseThrow(() -> noEncontrado(id));
        pedidos.bloquear(pedidoId);
        return envios.buscarCompleto(id).orElseThrow(() -> noEncontrado(id));
    }

    private EnvioResponse mover(Envio envio, EstadoEnvio nuevo) {
        if (!envio.getEstadoEnvio().puedePasarA(nuevo)) {
            throw new ConflictoException("No se puede cambiar el envío de %s a %s".formatted(
                    envio.getEstadoEnvio(), nuevo));
        }
        Pedido pedido = envio.getPedido();
        switch (nuevo) {
            case EN_TRANSITO -> envio.marcarEnTransito();
            case ENTREGADO -> envio.marcarEntregado();
            case CANCELADO -> {
                envio.marcarCancelado();
                if (pedido.getReferenciaSaga() != null) {
                    catalogo.anularReserva(pedido.getReferenciaSaga(), envio.getParte().getDetalles().stream()
                            .map(DetallePedido::getProductoId).toList());
                }
            }
            case PENDIENTE -> throw new IllegalStateException("Ningún estado vuelve a PENDIENTE");
        }
        pedido.setEstado(EstadoPedido.segunEnvios(pedido.getEstado(),
                envios.listarPorPedido(pedido.getId()).stream().map(Envio::getEstadoEnvio).toList()));
        return EnvioResponse.desde(envio);
    }

    private static RecursoNoEncontradoException noEncontrado(Long id) {
        return new RecursoNoEncontradoException("Envío " + id + " no encontrado");
    }

    /** La identidad se fija al coger la conexión: la transacción se abre ya como sistema. */
    private <T> T comoSistema(Supplier<T> accion) {
        return ContextoRls.comoSistema(() -> transaccion.execute(estado -> accion.get()));
    }
}
