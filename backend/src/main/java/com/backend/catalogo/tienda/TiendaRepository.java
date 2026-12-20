package com.backend.catalogo.tienda;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TiendaRepository extends JpaRepository<Tienda, Short> {

    /** Para la purga de imágenes: la portada subida desde el panel sigue en uso. */
    @Query("SELECT t.portadaUrl FROM Tienda t WHERE t.portadaUrl LIKE CONCAT(:prefijo, '%')")
    List<String> portadasQueEmpiezanPor(@Param("prefijo") String prefijo);
}
