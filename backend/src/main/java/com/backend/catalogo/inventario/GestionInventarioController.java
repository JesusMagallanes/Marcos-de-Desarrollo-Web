package com.backend.catalogo.inventario;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.backend.catalogo.inventario.dto.InventarioDtos.AjusteRequest;
import com.backend.catalogo.inventario.dto.InventarioDtos.ItemInventario;
import com.backend.catalogo.inventario.dto.InventarioDtos.MinimoRequest;
import com.backend.catalogo.inventario.dto.InventarioDtos.MovimientoResponse;
import com.backend.catalogo.inventario.dto.InventarioDtos.ResumenInventario;
import com.backend.catalogo.inventario.dto.InventarioDtos.Situacion;
import com.backend.catalogo.producto.dto.ProductoDtos.PaginaResponse;
import com.backend.shared.seguridad.JwtUtils;
import com.backend.shared.validacion.Limites;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

/**
 * El inventario para las personas: ajustes con motivo e historial.
 *
 * <p>Las reservas de las compras siguen sin tener endpoint: eso solo lo mueve el
 * checkout, desde dentro.
 */
@RestController
@RequestMapping("/api/productos")
@Validated
@RequiredArgsConstructor
public class GestionInventarioController {

    private static final String PERSONAL = "hasAuthority('PERMISO_PRODUCTOS_GESTIONAR')";
    private static final String COLABORADOR = "hasAuthority('PERMISO_PRODUCTOS_PROPIOS')";

    private final GestionInventario servicio;

    @GetMapping("/inventario")
    @PreAuthorize(PERSONAL)
    public PaginaResponse<ItemInventario> listar(
            @RequestParam(defaultValue = "") @Size(max = 100) String q,
            @RequestParam(required = false) Situacion situacion,
            @RequestParam(defaultValue = "0") @PositiveOrZero int page,
            @RequestParam(defaultValue = "25") @Positive @Max(Limites.MAX_PAGINA) int size) {
        return servicio.listar(q, situacion, page, size);
    }

    @GetMapping("/inventario/resumen")
    @PreAuthorize(PERSONAL)
    public ResumenInventario resumen() {
        return servicio.resumen();
    }

    @PostMapping("/{id}/ajustes")
    @PreAuthorize(PERSONAL)
    public ItemInventario ajustar(@PathVariable @Positive Long id, @Valid @RequestBody AjusteRequest dto,
            @AuthenticationPrincipal Jwt jwt) {
        return servicio.ajustar(id, dto.cantidad(), dto.motivo(), JwtUtils.uidDe(jwt));
    }

    @PutMapping("/{id}/stock-minimo")
    @PreAuthorize(PERSONAL)
    public ItemInventario fijarMinimo(@PathVariable @Positive Long id, @Valid @RequestBody MinimoRequest dto) {
        return servicio.fijarMinimo(id, dto.minimo());
    }

    @GetMapping("/{id}/movimientos")
    @PreAuthorize(PERSONAL)
    public PaginaResponse<MovimientoResponse> movimientos(@PathVariable @Positive Long id,
            @RequestParam(defaultValue = "0") @PositiveOrZero int page,
            @RequestParam(defaultValue = "25") @Positive @Max(Limites.MAX_PAGINA) int size) {
        return servicio.movimientos(id, page, size);
    }

    @PostMapping("/mios/{id}/ajustes")
    @PreAuthorize(COLABORADOR)
    public ItemInventario ajustarPropio(@PathVariable @Positive Long id, @Valid @RequestBody AjusteRequest dto,
            @AuthenticationPrincipal Jwt jwt) {
        return servicio.ajustarPropio(id, dto.cantidad(), dto.motivo(), JwtUtils.uidDe(jwt));
    }

    @GetMapping("/mios/{id}/movimientos")
    @PreAuthorize(COLABORADOR)
    public PaginaResponse<MovimientoResponse> movimientosPropios(@PathVariable @Positive Long id,
            @RequestParam(defaultValue = "0") @PositiveOrZero int page,
            @RequestParam(defaultValue = "25") @Positive @Max(Limites.MAX_PAGINA) int size,
            @AuthenticationPrincipal Jwt jwt) {
        return servicio.movimientosPropios(id, JwtUtils.uidDe(jwt), page, size);
    }
}
