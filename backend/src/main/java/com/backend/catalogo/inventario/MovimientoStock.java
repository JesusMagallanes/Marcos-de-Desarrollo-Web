package com.backend.catalogo.inventario;

import java.time.Instant;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Una línea del historial de stock. Se añade y no se vuelve a tocar. */
@Entity
@Immutable
@Table(schema = "catalogo", name = "movimiento_stock")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class MovimientoStock {

    public enum Tipo {
        /** Existencias con las que nace el producto. */
        ALTA,
        /** Una compra se lleva unidades. */
        RESERVA,
        /** Vuelven: no se pagó, caducó o se canceló el pedido. */
        DEVOLUCION,
        /** Alguien lo cambió a mano, con su motivo. */
        AJUSTE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "producto_id", nullable = false)
    private Long productoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Tipo tipo;

    /** Con signo: lo que entra suma, lo que sale resta. */
    @Column(nullable = false)
    private Integer cantidad;

    @Column(name = "stock_resultante", nullable = false)
    private Integer stockResultante;

    @Column(nullable = false, length = 200)
    private String motivo;

    @Column(length = 80)
    private String referencia;

    @Column(name = "usuario_id")
    private Long usuarioId;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @PrePersist
    void alCrear() {
        if (creadoEn == null) {
            creadoEn = Instant.now();
        }
    }
}
