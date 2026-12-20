package com.backend.catalogo.afiliada;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.backend.catalogo.afiliada.dto.TiendaAfiliadaDtos.SuspensionRequest;
import com.backend.catalogo.afiliada.dto.TiendaAfiliadaDtos.TiendaSupervisada;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * La tienda madre supervisando a las demás.
 *
 * <p>Suspender pide el mismo permiso que aprobar a un vendedor, porque es deshacerlo.
 * Ver la lista lo puede también quien revisa productos: necesita saber de quién son.
 */
@RestController
@RequestMapping("/api/tiendas/admin")
@Validated
@RequiredArgsConstructor
public class SupervisionTiendasController {

    private final TiendaAfiliadaService servicio;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('PERMISO_USUARIOS_GESTIONAR', 'PERMISO_PRODUCTOS_GESTIONAR')")
    public List<TiendaSupervisada> listar() {
        return servicio.supervisar();
    }

    @PostMapping("/{id}/suspender")
    @PreAuthorize("hasAuthority('PERMISO_USUARIOS_GESTIONAR')")
    public TiendaSupervisada suspender(@PathVariable @Positive Long id,
            @Valid @RequestBody SuspensionRequest dto, @AuthenticationPrincipal Jwt jwt) {
        return servicio.suspender(id, dto.motivo(), jwt.getSubject());
    }

    @PostMapping("/{id}/reactivar")
    @PreAuthorize("hasAuthority('PERMISO_USUARIOS_GESTIONAR')")
    public TiendaSupervisada reactivar(@PathVariable @Positive Long id, @AuthenticationPrincipal Jwt jwt) {
        return servicio.reactivar(id, jwt.getSubject());
    }
}
