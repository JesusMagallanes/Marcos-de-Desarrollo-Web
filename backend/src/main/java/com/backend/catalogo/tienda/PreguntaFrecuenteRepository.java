package com.backend.catalogo.tienda;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PreguntaFrecuenteRepository extends JpaRepository<PreguntaFrecuente, Long> {

    List<PreguntaFrecuente> findByPublicadaTrueOrderByPosicionAscIdAsc();

    List<PreguntaFrecuente> findAllByOrderByPosicionAscIdAsc();
}
