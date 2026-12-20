package com.backend.catalogo.afiliada;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * La tienda de un vendedor, con su página pública en {@code /tienda/<slug>}.
 *
 * <p>No confundir con {@link com.backend.catalogo.tienda.Tienda}, que son los datos
 * de la tienda madre. Sus productos son los que llevan el mismo {@code propietarioId}.
 */
@Entity
@Table(schema = "catalogo", name = "tienda_afiliada")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TiendaAfiliada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "propietario_id", nullable = false, updatable = false)
    private Long propietarioId;

    @Column(nullable = false, length = 120)
    private String nombre;

    /** Se fija al abrirla: cambiar el nombre no rompe los enlaces ya compartidos. */
    @Column(nullable = false, updatable = false, length = 120)
    private String slug;

    @Column(length = 1000)
    private String descripcion;

    @Column(name = "logo_url", length = 1000)
    private String logoUrl;

    @Column(name = "portada_url", length = 1000)
    private String portadaUrl;

    /** Cada tienda envía lo suyo: plazos y cobertura, en sus palabras. */
    @Column(name = "informacion_envio", length = 500)
    private String informacionEnvio;

    /** Lo que cobra por enviar. {@code null}: no ha puesto tarifa y vale la de SmartZone. */
    @Column(name = "costo_envio", precision = 8, scale = 2)
    private BigDecimal costoEnvio;

    /** Desde qué importe no cobra el envío. {@code null}: siempre lo cobra. */
    @Column(name = "envio_gratis_desde", precision = 10, scale = 2)
    private BigDecimal envioGratisDesde;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    @Builder.Default
    private EstadoTienda estado = EstadoTienda.ACTIVA;

    /** Lo lee el vendedor, para saber qué arreglar. */
    @Column(name = "motivo_suspension", length = 500)
    private String motivoSuspension;

    @Column(name = "creada_en", nullable = false, updatable = false)
    private Instant creadaEn;

    public boolean estaActiva() {
        return estado == EstadoTienda.ACTIVA;
    }

    public void suspender(String motivo) {
        this.estado = EstadoTienda.SUSPENDIDA;
        this.motivoSuspension = motivo;
    }

    public void reactivar() {
        this.estado = EstadoTienda.ACTIVA;
        this.motivoSuspension = null;
    }

    @PrePersist
    void alCrear() {
        if (creadaEn == null) {
            creadaEn = Instant.now();
        }
    }
}
