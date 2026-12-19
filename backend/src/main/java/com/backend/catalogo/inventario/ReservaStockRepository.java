package com.backend.catalogo.inventario;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface ReservaStockRepository extends JpaRepository<ReservaStock, Long> {

    /**
     * Las líneas de una compra, bloqueadas hasta el final de la transacción.
     *
     * <p>Confirmar, liberar y caducar pueden coincidir sobre la misma compra. Sin el
     * bloqueo las tres la veían ACTIVA y el stock volvía dos veces. Van ordenadas por
     * producto para que todo el mundo bloquee en el mismo orden.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ReservaStock r WHERE r.referencia = :referencia ORDER BY r.productoId")
    List<ReservaStock> bloquearPorReferencia(@Param("referencia") String referencia);

    @Query("""
            SELECT DISTINCT r.referencia FROM ReservaStock r
            WHERE r.estado = com.backend.catalogo.inventario.ReservaStock$Estado.ACTIVA
              AND r.expiraEn < :limite
            """)
    List<String> referenciasCaducadas(@Param("limite") Instant limite);

    @Query("""
            SELECT COALESCE(SUM(r.cantidad), 0L) FROM ReservaStock r
            WHERE r.productoId = :productoId
              AND r.estado = com.backend.catalogo.inventario.ReservaStock$Estado.ACTIVA
            """)
    long unidadesApartadas(@Param("productoId") Long productoId);

    /** ¿Entró alguna vez en una compra? Entonces no se puede borrar. */
    boolean existsByProductoId(Long productoId);
}
