package com.backend.catalogo.inventario.dto;

import java.time.Instant;

import com.backend.catalogo.inventario.MovimientoStock;
import com.backend.shared.validacion.Saneador;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class InventarioDtos {

    public static final int STOCK_MAXIMO = 1_000_000;

    private InventarioDtos() {
    }

    public enum Situacion {
        AGOTADO, BAJO, NORMAL
    }

    /** Una fila del panel. {@code stock} es lo vendible; {@code reservado}, lo que se está pagando. */
    public record ItemInventario(Long productoId, String nombre, String imageUrl,
            Integer stock, Long reservado, Integer stockMinimo) {

        @JsonProperty
        public Situacion situacion() {
            if (stock == 0) {
                return Situacion.AGOTADO;
            }
            return stock <= stockMinimo ? Situacion.BAJO : Situacion.NORMAL;
        }
    }

    public record ResumenInventario(Long productos, Long unidades, Long bajos, Long agotados) {
    }

    public record MovimientoResponse(Long id, MovimientoStock.Tipo tipo, Integer cantidad,
            Integer stockResultante, String motivo, String referencia, Long usuarioId, Instant creadoEn) {

        public static MovimientoResponse desde(MovimientoStock m) {
            return new MovimientoResponse(m.getId(), m.getTipo(), m.getCantidad(), m.getStockResultante(),
                    m.getMotivo(), m.getReferencia(), m.getUsuarioId(), m.getCreadoEn());
        }

        /** Para el colaborador: la referencia de la compra lleva dentro el id del comprador. */
        public static MovimientoResponse sinComprador(MovimientoStock m) {
            return new MovimientoResponse(m.getId(), m.getTipo(), m.getCantidad(), m.getStockResultante(),
                    m.getMotivo(), null, m.getUsuarioId(), m.getCreadoEn());
        }
    }

    /**
     * Cuánto entra o sale, no cuánto queda: si se mandara el total, se pisarían las
     * ventas hechas con el formulario abierto.
     */
    public record AjusteRequest(
            @NotNull @Min(-STOCK_MAXIMO) @Max(STOCK_MAXIMO) Integer cantidad,
            @NotBlank(message = "Indica el motivo del ajuste") @Size(max = 200) String motivo) {

        public AjusteRequest {
            motivo = Saneador.texto(motivo);
        }
    }

    public record MinimoRequest(@NotNull @Min(0) @Max(STOCK_MAXIMO) Integer minimo) {
    }
}
