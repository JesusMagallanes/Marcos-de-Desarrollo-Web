package com.backend.catalogo.tienda;

import java.util.List;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.backend.catalogo.tienda.dto.TiendaDtos.PreguntaRequest;
import com.backend.catalogo.tienda.dto.TiendaDtos.PreguntaResponse;
import com.backend.shared.config.CacheConfig;
import com.backend.shared.error.RecursoNoEncontradoException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PreguntaFrecuenteService {

    private final PreguntaFrecuenteRepository repositorio;

    /** Lo que ve la tienda. */
    @Cacheable(cacheNames = CacheConfig.TIENDA, key = "'preguntas'")
    public List<PreguntaResponse> listarPublicadas() {
        return repositorio.findByPublicadaTrueOrderByPosicionAscIdAsc().stream()
                .map(PreguntaResponse::desde).toList();
    }

    /** Lo que ve el panel: también los borradores. */
    public List<PreguntaResponse> listarTodas() {
        return repositorio.findAllByOrderByPosicionAscIdAsc().stream()
                .map(PreguntaResponse::desde).toList();
    }

    @Transactional
    @CacheEvict(cacheNames = CacheConfig.TIENDA, allEntries = true)
    public PreguntaResponse crear(PreguntaRequest dto) {
        return PreguntaResponse.desde(repositorio.save(PreguntaFrecuente.builder()
                .pregunta(dto.pregunta())
                .respuesta(dto.respuesta())
                .posicion(dto.posicion())
                .publicada(dto.publicada())
                .build()));
    }

    @Transactional
    @CacheEvict(cacheNames = CacheConfig.TIENDA, allEntries = true)
    public PreguntaResponse actualizar(Long id, PreguntaRequest dto) {
        PreguntaFrecuente p = buscar(id);
        p.setPregunta(dto.pregunta());
        p.setRespuesta(dto.respuesta());
        p.setPosicion(dto.posicion());
        p.setPublicada(dto.publicada());
        return PreguntaResponse.desde(repositorio.save(p));
    }

    @Transactional
    @CacheEvict(cacheNames = CacheConfig.TIENDA, allEntries = true)
    public void eliminar(Long id) {
        repositorio.delete(buscar(id));
    }

    private PreguntaFrecuente buscar(Long id) {
        return repositorio.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Pregunta " + id + " no encontrada"));
    }
}
