package com.backend.catalogo.afiliada;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TiendaAfiliadaRepository extends JpaRepository<TiendaAfiliada, Long> {

    Optional<TiendaAfiliada> findByPropietarioId(Long propietarioId);

    Optional<TiendaAfiliada> findBySlugAndEstado(String slug, EstadoTienda estado);

    boolean existsBySlug(String slug);

    boolean existsByPropietarioId(Long propietarioId);

    Optional<TiendaAfiliada> findByNombreIgnoreCase(String nombre);

    List<TiendaAfiliada> findAllByOrderByNombreAsc();

    /** El directorio: las activas que ya tienen algo a la venta. */
    @Query("""
            SELECT t FROM TiendaAfiliada t
            WHERE t.estado = com.backend.catalogo.afiliada.EstadoTienda.ACTIVA
              AND EXISTS (SELECT p.id FROM Producto p
                          WHERE p.propietarioId = t.propietarioId
                            AND p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO)
            ORDER BY t.nombre, t.id
            """)
    Page<TiendaAfiliada> listarConVentas(Pageable pagina);

    /** La tienda que vende un producto. Vacío si es de la tienda madre. */
    @Query("""
            SELECT t FROM TiendaAfiliada t, Producto p
            WHERE p.id = :productoId AND t.propietarioId = p.propietarioId
              AND t.estado = com.backend.catalogo.afiliada.EstadoTienda.ACTIVA
            """)
    Optional<TiendaAfiliada> buscarDelProducto(@Param("productoId") Long productoId);

    /** Para la purga de imágenes: el logo y la portada siguen en uso. */
    @Query("""
            SELECT t.logoUrl FROM TiendaAfiliada t WHERE t.logoUrl LIKE CONCAT(:prefijo, '%')
            UNION ALL
            SELECT t.portadaUrl FROM TiendaAfiliada t WHERE t.portadaUrl LIKE CONCAT(:prefijo, '%')
            """)
    List<String> imagenesQueEmpiezanPor(@Param("prefijo") String prefijo);
}
