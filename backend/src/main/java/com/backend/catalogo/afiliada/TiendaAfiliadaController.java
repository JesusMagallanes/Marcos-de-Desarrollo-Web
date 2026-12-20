package com.backend.catalogo.afiliada;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.backend.catalogo.afiliada.dto.TiendaAfiliadaDtos.MiTienda;
import com.backend.catalogo.afiliada.dto.TiendaAfiliadaDtos.MiTiendaRequest;
import com.backend.catalogo.afiliada.dto.TiendaAfiliadaDtos.TiendaPublica;
import com.backend.catalogo.producto.FiltroProductos.Orden;
import com.backend.catalogo.producto.dto.ProductoDtos.PaginaResponse;
import com.backend.catalogo.producto.dto.ProductoDtos.ProductoResponse;
import com.backend.shared.seguridad.JwtUtils;
import com.backend.shared.validacion.Limites;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

/** Las tiendas afiliadas: la vitrina, pública, y la ficha que edita su dueño. */
@RestController
@RequestMapping("/api")
@Validated
@RequiredArgsConstructor
public class TiendaAfiliadaController {

    private final TiendaAfiliadaService servicio;

    @GetMapping("/tiendas")
    public PaginaResponse<TiendaPublica> listar(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "24") @Min(1) @Max(Limites.MAX_PAGINA) int size) {
        return servicio.listar(page, size);
    }

    @GetMapping("/tiendas/{slug}")
    public TiendaPublica porSlug(
            @PathVariable @Pattern(regexp = Limites.SLUG, message = "Slug no válido") String slug) {
        return servicio.porSlug(slug);
    }

    @GetMapping("/tiendas/{slug}/productos")
    public PaginaResponse<ProductoResponse> productos(
            @PathVariable @Pattern(regexp = Limites.SLUG, message = "Slug no válido") String slug,
            @RequestParam(required = false) @Size(max = 20) String orden,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "12") @Min(1) @Max(Limites.MAX_PAGINA) int size) {
        return servicio.productosDe(slug, Orden.de(orden), page, size);
    }

    /** Quién vende el producto. 204 si es de la tienda madre. */
    @GetMapping("/productos/{id}/tienda")
    public ResponseEntity<TiendaPublica> delProducto(@PathVariable @Positive Long id) {
        return servicio.delProducto(id).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** 204 si todavía no la ha creado. */
    @GetMapping("/tiendas/mia")
    @PreAuthorize("hasAuthority('PERMISO_PRODUCTOS_PROPIOS')")
    public ResponseEntity<MiTienda> mia(@AuthenticationPrincipal Jwt jwt) {
        return servicio.mia(JwtUtils.uidDe(jwt)).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** El dueño sale del token: nadie puede editar la tienda de otro. */
    @PutMapping("/tiendas/mia")
    @PreAuthorize("hasAuthority('PERMISO_PRODUCTOS_PROPIOS')")
    public MiTienda guardar(@Valid @RequestBody MiTiendaRequest dto, @AuthenticationPrincipal Jwt jwt) {
        return servicio.guardar(JwtUtils.uidDe(jwt), dto);
    }
}
