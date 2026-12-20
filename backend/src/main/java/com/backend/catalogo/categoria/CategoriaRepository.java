package com.backend.catalogo.categoria;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CategoriaRepository extends JpaRepository<Categoria, Long> {

    Optional<Categoria> findBySlug(String slug);

    boolean existsByName(String name);

    /** Cuantas cuelgan de esta. Cero es condicion para poder borrarla. */
    long countByPadreId(Long padreId);

    boolean existsBySlug(String slug);

    List<Categoria> findAllByOrderByNameAsc();

    /** Productos publicados colgados directamente de cada categoría: {@code [id, cuántos]}. */
    @Query("""
            SELECT p.categoria.id, COUNT(p) FROM Producto p
            WHERE p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO
            GROUP BY p.categoria.id
            """)
    List<Object[]> contarProductos();

    /** Para la purga de imágenes: la foto de una categoría sigue en uso. */
    @Query("SELECT c.imagenUrl FROM Categoria c WHERE c.imagenUrl LIKE CONCAT(:prefijo, '%')")
    List<String> imagenesQueEmpiezanPor(@Param("prefijo") String prefijo);
}
