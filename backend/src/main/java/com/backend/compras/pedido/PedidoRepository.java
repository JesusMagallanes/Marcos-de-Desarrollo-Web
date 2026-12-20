package com.backend.compras.pedido;

import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PedidoRepository extends JpaRepository<Pedido, Long> {

    /**
     * Lo que el comprador ha comprado de verdad.
     *
     * <p>Filtra por estado a propósito: antes devolvía TODOS sus pedidos y en
     * «Mis compras» aparecían los checkouts abandonados —PENDIENTE— y los que la
     * saga canceló al no llegar el pago. El comprador veía una lista de pedidos
     * de cosas que no tenía, sin saber si le habían cobrado por alguna.
     *
     * <p>Los estados llegan por parámetro y no escritos aquí para que la regla
     * viva en un solo sitio: {@link EstadoPedido#COMPRADOS}.
     */
    @Query("""
            SELECT DISTINCT p FROM Pedido p
            LEFT JOIN FETCH p.detalles
            LEFT JOIN FETCH p.metodoPago
            WHERE p.usuarioId = :usuarioId
              AND p.estado IN :estados
            ORDER BY p.creadoEn DESC
            """)
    List<Pedido> listarComprasDeUsuario(@Param("usuarioId") Long usuarioId,
            @Param("estados") Collection<EstadoPedido> estados);

    @Query("""
            SELECT DISTINCT p FROM Pedido p
            LEFT JOIN FETCH p.detalles
            LEFT JOIN FETCH p.metodoPago
            ORDER BY p.creadoEn DESC
            """)
    List<Pedido> listarTodos();

    @Query("""
            SELECT DISTINCT p FROM Pedido p
            LEFT JOIN FETCH p.detalles
            LEFT JOIN FETCH p.metodoPago
            WHERE p.estado = :estado
            ORDER BY p.creadoEn DESC
            """)
    List<Pedido> listarPorEstado(@Param("estado") EstadoPedido estado);

    @Query("""
            SELECT p FROM Pedido p
            LEFT JOIN FETCH p.detalles
            LEFT JOIN FETCH p.metodoPago
            WHERE p.id = :id
            """)
    Optional<Pedido> buscarConDetalles(@Param("id") Long id);

    /** Nadie más mueve este pedido ni sus envíos hasta que acabe la transacción. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Pedido p WHERE p.id = :id")
    Optional<Pedido> bloquear(@Param("id") Long id);

    /** Idempotencia del webhook: un mismo pago no genera dos pedidos. */
    Optional<Pedido> findByPaymentId(String paymentId);

    boolean existsByPaymentId(String paymentId);

    /**
     * ¿Este usuario llegó a comprar este producto?
     *
     * <p>Lo pregunta `catalogo` antes de dejar valorar: sin esto, cualquiera con
     * una cuenta podía puntuar cualquier cosa sin haberla comprado nunca, que es
     * como se llenan de reseñas falsas las tiendas.
     *
     * <p>Cuentan los estados en los que el dinero ya se cobró. Un PENDIENTE es
     * una compra empezada y no pagada: quien la abandona no ha comprado nada. Un
     * CANCELADO tampoco, y ademas se le devolvio el dinero.
     *
     * <p>Con varias tiendas se mira también el paquete de ese producto: si se canceló, o
     * si se paga al recibir y todavía no ha salido, no hay nada que valorar aunque el
     * resto del pedido ya esté en camino.
     */
    @Query("""
            SELECT COUNT(d) > 0 FROM Pedido p JOIN p.detalles d
            WHERE p.usuarioId = :usuarioId
              AND d.productoId = :productoId
              AND p.estado IN :estados
              AND NOT EXISTS (
                  SELECT e.id FROM Envio e JOIN e.parte t
                  WHERE t = d.parte
                    AND (e.estadoEnvio = com.backend.compras.envio.EstadoEnvio.CANCELADO
                         OR (t.contraEntrega = true
                             AND e.estadoEnvio = com.backend.compras.envio.EstadoEnvio.PENDIENTE)))
            """)
    boolean comproElProducto(@Param("usuarioId") Long usuarioId,
            @Param("productoId") Long productoId,
            @Param("estados") Collection<EstadoPedido> estados);
}
