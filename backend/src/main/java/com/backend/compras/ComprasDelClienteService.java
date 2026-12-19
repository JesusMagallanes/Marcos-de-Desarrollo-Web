package com.backend.compras;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import com.backend.catalogo.ComprasDelCliente;
import com.backend.compras.envio.EnvioService;
import com.backend.compras.pedido.PedidoService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Responde a lo que el catálogo pregunta sobre las compras de un cliente. */
@Service
@RequiredArgsConstructor
@Slf4j
public class ComprasDelClienteService implements ComprasDelCliente {

    private static final TypeReference<List<Map<String, Object>>> FILAS = new TypeReference<>() {
    };

    private final PedidoService pedidos;
    private final EnvioService envios;
    private final JsonMapper json;

    @Override
    public boolean comproElProducto(Long usuarioId, Long productoId) {
        return pedidos.comproElProducto(usuarioId, productoId);
    }

    @Override
    public Optional<PedidosDelCliente> pedidosDe(Long usuarioId) {
        try {
            return Optional.of(new PedidosDelCliente(
                    json.convertValue(pedidos.misCompras(usuarioId), FILAS),
                    json.convertValue(envios.misEnvios(usuarioId), FILAS)));
        } catch (DataAccessException ex) {
            log.warn("No se pudieron consultar los pedidos para el chat: {}", ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
