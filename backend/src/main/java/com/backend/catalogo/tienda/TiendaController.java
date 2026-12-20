package com.backend.catalogo.tienda;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.backend.catalogo.tienda.dto.TiendaDtos.TiendaRequest;
import com.backend.catalogo.tienda.dto.TiendaDtos.TiendaResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Los datos de la tienda. Un recurso único: se lee y se reemplaza, no se crea ni se borra. */
@RestController
@RequestMapping("/api/tienda")
@RequiredArgsConstructor
public class TiendaController {

    private final TiendaService servicio;

    @GetMapping
    public TiendaResponse obtener() {
        return servicio.obtener();
    }

    @PutMapping
    @PreAuthorize("hasAuthority('PERMISO_TIENDA_GESTIONAR')")
    public TiendaResponse actualizar(@Valid @RequestBody TiendaRequest dto) {
        return servicio.actualizar(dto);
    }
}
