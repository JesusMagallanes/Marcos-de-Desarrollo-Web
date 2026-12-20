package com.backend.catalogo.tienda;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.backend.catalogo.tienda.dto.TiendaDtos.TiendaRequest;
import com.backend.catalogo.tienda.dto.TiendaDtos.TiendaResponse;
import com.backend.shared.config.CacheConfig;
import com.backend.shared.error.RecursoNoEncontradoException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TiendaService {

    private final TiendaRepository repositorio;

    @Cacheable(cacheNames = CacheConfig.TIENDA, key = "'datos'")
    public TiendaResponse obtener() {
        return TiendaResponse.desde(buscar());
    }

    @Transactional
    @CacheEvict(cacheNames = CacheConfig.TIENDA, allEntries = true)
    public TiendaResponse actualizar(TiendaRequest dto) {
        Tienda t = buscar();
        t.setNombre(dto.nombre());
        t.setTitular(dto.titular());
        t.setPresentacion(dto.presentacion());
        t.setPortadaUrl(dto.portadaUrl());
        t.setDescripcion(dto.descripcion());
        t.setInformacionEnvio(dto.informacionEnvio());
        t.setTelefono(dto.telefono());
        t.setWhatsapp(dto.whatsapp());
        t.setCorreo(dto.correo());
        t.setHorario(dto.horario());
        // Se cambia el contenido y no el mapa: Hibernate calcula así qué filas tocar.
        t.getRedes().keySet().retainAll(dto.redes().keySet());
        t.getRedes().putAll(dto.redes());
        return TiendaResponse.desde(repositorio.save(t));
    }

    private Tienda buscar() {
        return repositorio.findById(Tienda.UNICA)
                .orElseThrow(() -> new RecursoNoEncontradoException("La tienda no tiene datos guardados"));
    }
}
