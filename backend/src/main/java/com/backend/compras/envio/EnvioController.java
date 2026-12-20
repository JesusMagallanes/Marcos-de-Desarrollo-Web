package com.backend.compras.envio;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.backend.compras.envio.dto.EnvioDtos.CambioEstadoEnvio;
import com.backend.compras.envio.dto.EnvioDtos.EnvioResponse;
import com.backend.compras.envio.dto.EnvioDtos.TarifaResponse;
import com.backend.shared.security.UsuarioAutenticado;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/envios")
@RequiredArgsConstructor
public class EnvioController {

    private final EnvioService servicio;
    private final TarifaEnvio tarifa;
    private final SeguimientoEnvios seguimiento;

    /** Lo que se cobra por el envío, para anunciar lo mismo que se cobra. */
    @GetMapping("/tarifa")
    public TarifaResponse tarifa() {
        return new TarifaResponse(tarifa.umbralGratis(), tarifa.costo());
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('PERMISO_ENVIOS_GESTIONAR', 'PERMISO_PEDIDOS_GESTIONAR')")
    public List<EnvioResponse> listar(@RequestParam(required = false) EstadoEnvio estado) {
        return servicio.listar(estado);
    }

    @GetMapping("/mios")
    public List<EnvioResponse> mios(UsuarioAutenticado usuario) {
        return servicio.misEnvios(usuario.id());
    }

    /** Lo que un vendedor tiene que enviar. El vendedor sale del token. */
    @GetMapping("/ventas")
    @PreAuthorize("hasAuthority('PERMISO_PRODUCTOS_PROPIOS')")
    public List<EnvioResponse> ventas(UsuarioAutenticado usuario) {
        return servicio.ventasDe(usuario.id());
    }

    @PatchMapping("/ventas/{id}/estado")
    @PreAuthorize("hasAuthority('PERMISO_PRODUCTOS_PROPIOS')")
    public EnvioResponse cambiarMiVenta(@PathVariable Long id, @Valid @RequestBody CambioEstadoEnvio dto,
            UsuarioAutenticado usuario) {
        return seguimiento.cambiarDelVendedor(usuario.id(), id, dto.estadoEnvio());
    }

    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasAnyAuthority('PERMISO_ENVIOS_GESTIONAR', 'PERMISO_PEDIDOS_GESTIONAR')")
    public EnvioResponse cambiarEstado(@PathVariable Long id, @Valid @RequestBody CambioEstadoEnvio dto) {
        return seguimiento.cambiar(id, dto.estadoEnvio());
    }
}
