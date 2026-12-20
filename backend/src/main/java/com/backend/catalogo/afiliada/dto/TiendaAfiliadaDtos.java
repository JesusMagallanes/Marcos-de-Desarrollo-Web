package com.backend.catalogo.afiliada.dto;

import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Digits;
import java.math.BigDecimal;
import com.backend.catalogo.CondicionesDeCompra;
import java.time.Instant;

import com.backend.catalogo.afiliada.EstadoTienda;
import com.backend.catalogo.afiliada.TiendaAfiliada;
import com.backend.shared.validacion.Saneador;
import com.backend.shared.validacion.UrlSegura;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class TiendaAfiliadaDtos {

    private TiendaAfiliadaDtos() {
    }

    /** Cuántos productos tiene una tienda y en qué situación. */
    public record ConteoTienda(Long propietarioId, long enVenta, long pendientes, long total,
            long unidades) {

        public static ConteoTienda vacio(Long propietarioId) {
            return new ConteoTienda(propietarioId, 0, 0, 0, 0);
        }
    }

    /**
     * Lo que ve cualquiera. Sin el dueño ni nada de la supervisión.
     *
     * @param costoEnvio       lo que se cobra de verdad, sea tarifa suya o la de SmartZone
     * @param envioGratisDesde {@code null} si siempre se cobra
     */
    public record TiendaPublica(String nombre, String slug, String descripcion, String logoUrl,
            String portadaUrl, String informacionEnvio, BigDecimal costoEnvio,
            BigDecimal envioGratisDesde, Instant creadaEn, long totalProductos) {

        public static TiendaPublica desde(TiendaAfiliada t, ConteoTienda conteo,
                CondicionesDeCompra madre) {
            boolean propia = t.getCostoEnvio() != null;
            return new TiendaPublica(t.getNombre(), t.getSlug(), t.getDescripcion(), t.getLogoUrl(),
                    t.getPortadaUrl(), t.getInformacionEnvio(),
                    propia ? t.getCostoEnvio() : madre.costoDeEnvio(),
                    propia ? t.getEnvioGratisDesde() : madre.envioGratisDesde(),
                    t.getCreadaEn(), conteo.enVenta());
        }
    }

    /** Lo que ve su dueño. */
    public record MiTienda(String nombre, String slug, String descripcion, String logoUrl,
            String portadaUrl, String informacionEnvio, BigDecimal costoEnvio,
            BigDecimal envioGratisDesde, EstadoTienda estado, String motivoSuspension) {

        public static MiTienda desde(TiendaAfiliada t) {
            return new MiTienda(t.getNombre(), t.getSlug(), t.getDescripcion(), t.getLogoUrl(),
                    t.getPortadaUrl(), t.getInformacionEnvio(), t.getCostoEnvio(),
                    t.getEnvioGratisDesde(), t.getEstado(), t.getMotivoSuspension());
        }
    }

    /** Lo que ve la tienda madre para supervisarla. */
    public record TiendaSupervisada(Long id, Long propietarioId, String nombre, String slug,
            String logoUrl, EstadoTienda estado, String motivoSuspension, Instant creadaEn,
            long enVenta, long pendientes, long total, long unidades) {

        public static TiendaSupervisada desde(TiendaAfiliada t, ConteoTienda c) {
            return new TiendaSupervisada(t.getId(), t.getPropietarioId(), t.getNombre(), t.getSlug(),
                    t.getLogoUrl(), t.getEstado(), t.getMotivoSuspension(), t.getCreadaEn(),
                    c.enVenta(), c.pendientes(), c.total(), c.unidades());
        }
    }

    public record MiTiendaRequest(
            @NotBlank @Size(min = 3, max = 120, message = "El nombre va de 3 a 120 letras") String nombre,
            @Size(max = 1000) String descripcion,
            @Size(max = 1000) @UrlSegura String logoUrl,
            @Size(max = 1000) @UrlSegura String portadaUrl,
            @Size(max = 500) String informacionEnvio,
            @PositiveOrZero @Digits(integer = 3, fraction = 2) BigDecimal costoEnvio,
            @Positive @Digits(integer = 6, fraction = 2) BigDecimal envioGratisDesde) {

        public MiTiendaRequest {
            nombre = Saneador.texto(nombre);
            descripcion = Saneador.textoMultilineaONulo(descripcion);
            logoUrl = Saneador.textoONulo(logoUrl);
            portadaUrl = Saneador.textoONulo(portadaUrl);
            informacionEnvio = Saneador.textoMultilineaONulo(informacionEnvio);
            // Sin tarifa propia vale la de SmartZone entera, con su propio umbral.
            envioGratisDesde = costoEnvio == null ? null : envioGratisDesde;
        }
    }

    public record SuspensionRequest(
            @NotBlank @Size(min = 10, max = 500,
                    message = "Explica el motivo en 10 a 500 letras: el vendedor lo va a leer") String motivo) {

        public SuspensionRequest {
            motivo = Saneador.textoMultilinea(motivo);
        }
    }
}
