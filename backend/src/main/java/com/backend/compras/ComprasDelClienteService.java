package com.backend.compras;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.backend.catalogo.ComprasDelCliente;
import com.backend.compras.envio.EnvioService;
import com.backend.compras.pedido.EstadoPedido;
import com.backend.compras.pedido.PedidoRepository;
import com.backend.compras.pedido.dto.PedidoDtos.PedidoResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Responde a lo que el catálogo pregunta sobre las compras de un cliente.
 *
 * <p>Lee los pedidos del repositorio y no de {@code PedidoService}: ese servicio usa
 * el catálogo para devolver stock, y pasar por él cerraría un círculo.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ComprasDelClienteService implements ComprasDelCliente {

    private static final TypeReference<List<Map<String, Object>>> FILAS = new TypeReference<>() {
    };

    private final PedidoRepository pedidos;
    private final EnvioService envios;
    private final JsonMapper json;
    private final TransactionTemplate transaccion;

    @Override
    public boolean comproElProducto(Long usuarioId, Long productoId) {
        return pedidos.comproElProducto(usuarioId, productoId, EstadoPedido.COMPRADOS);
    }

    @Override
    public Optional<PedidosDelCliente> pedidosDe(Long usuarioId) {
        try {
            // En una transacción: las partes de cada pedido se cargan al recorrerlo.
            return Optional.of(transaccion.execute(estado -> new PedidosDelCliente(
                    json.convertValue(pedidos.listarComprasDeUsuario(usuarioId, EstadoPedido.EN_MIS_COMPRAS)
                            .stream().map(PedidoResponse::desde).toList(), FILAS),
                    json.convertValue(envios.misEnvios(usuarioId), FILAS))));
        } catch (DataAccessException ex) {
            log.warn("No se pudieron consultar los pedidos para el chat: {}", ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
