package com.backend.compras.envio;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EnvioRepository extends JpaRepository<Envio, Long> {

    /* Las listas traen ya la tienda y los productos de cada paquete. */

    @Query("""
            SELECT DISTINCT e FROM Envio e JOIN FETCH e.parte p LEFT JOIN FETCH p.detalles
            WHERE :estado IS NULL OR e.estadoEnvio = :estado
            ORDER BY e.id DESC
            """)
    List<Envio> listar(@Param("estado") EstadoEnvio estado);

    /** Los de quien compró. `usuario_id` es una columna de pedido: no sale de `compras`. */
    @Query("""
            SELECT DISTINCT e FROM Envio e JOIN FETCH e.parte p LEFT JOIN FETCH p.detalles
            WHERE e.pedido.usuarioId = :usuarioId
            ORDER BY e.id DESC
            """)
    List<Envio> listarPorUsuario(@Param("usuarioId") Long usuarioId);

    /** Los que tiene que enviar un vendedor. Sin pasar por el pedido, que no puede ver. */
    @Query("""
            SELECT DISTINCT e FROM Envio e JOIN FETCH e.parte p LEFT JOIN FETCH p.detalles
            WHERE p.propietarioId = :vendedorId
            ORDER BY e.id DESC
            """)
    List<Envio> listarPorVendedor(@Param("vendedorId") Long vendedorId);

    @Query("SELECT e FROM Envio e JOIN FETCH e.parte WHERE e.pedido.id = :pedidoId ORDER BY e.id")
    List<Envio> listarPorPedido(@Param("pedidoId") Long pedidoId);

    @Query("SELECT e FROM Envio e JOIN FETCH e.parte p LEFT JOIN FETCH p.detalles WHERE e.id = :id")
    Optional<Envio> buscarCompleto(@Param("id") Long id);

    @Query("SELECT e.pedido.id FROM Envio e WHERE e.id = :id")
    Optional<Long> pedidoDe(@Param("id") Long id);

    boolean existsByPedidoId(Long pedidoId);
}
