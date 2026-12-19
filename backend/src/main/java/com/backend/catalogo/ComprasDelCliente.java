package com.backend.catalogo;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Lo que {@code catalogo} necesita saber de las compras de alguien.
 *
 * <p>Es una interfaz de este módulo, y la implementa {@code compras}, para que la
 * dependencia vaya en un solo sentido: {@code compras} conoce el catálogo, el
 * catálogo no conoce las compras.
 *
 * <p>El id tiene que ser SIEMPRE el del usuario del JWT, nunca uno que llegue en la
 * petición. Además, RLS solo deja ver los pedidos propios.
 */
public interface ComprasDelCliente {

    /** ¿Compró esta persona este producto? Es lo que permite valorarlo. */
    boolean comproElProducto(Long usuarioId, Long productoId);

    /** Sus pedidos y envíos, para el chat. Vacío si no se pudieron consultar. */
    Optional<PedidosDelCliente> pedidosDe(Long usuarioId);

    /** En bruto, como los devuelve la API: el chat elige campo a campo qué usa. */
    record PedidosDelCliente(List<Map<String, Object>> pedidos, List<Map<String, Object>> envios) {
    }
}
