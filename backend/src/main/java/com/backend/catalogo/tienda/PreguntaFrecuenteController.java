package com.backend.catalogo.tienda;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.backend.catalogo.tienda.dto.TiendaDtos.PreguntaRequest;
import com.backend.catalogo.tienda.dto.TiendaDtos.PreguntaResponse;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/** Preguntas frecuentes. Lectura pública de lo publicado; el resto, del panel. */
@RestController
@RequestMapping("/api/preguntas")
@Validated
@RequiredArgsConstructor
public class PreguntaFrecuenteController {

    private final PreguntaFrecuenteService servicio;

    @GetMapping
    public List<PreguntaResponse> listar() {
        return servicio.listarPublicadas();
    }

    @GetMapping("/admin/todas")
    @PreAuthorize("hasAuthority('PERMISO_TIENDA_GESTIONAR')")
    public List<PreguntaResponse> listarTodas() {
        return servicio.listarTodas();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PERMISO_TIENDA_GESTIONAR')")
    public ResponseEntity<PreguntaResponse> crear(@Valid @RequestBody PreguntaRequest dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(servicio.crear(dto));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('PERMISO_TIENDA_GESTIONAR')")
    public PreguntaResponse actualizar(@PathVariable @Positive Long id,
            @Valid @RequestBody PreguntaRequest dto) {
        return servicio.actualizar(id, dto);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('PERMISO_TIENDA_GESTIONAR')")
    public ResponseEntity<Void> eliminar(@PathVariable @Positive Long id) {
        servicio.eliminar(id);
        return ResponseEntity.noContent().build();
    }
}
