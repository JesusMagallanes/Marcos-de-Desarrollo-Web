package com.backend.catalogo.tienda;

import java.util.EnumMap;
import java.util.Map;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.MapKeyEnumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Lo que la tienda dice de sí misma: portada, contacto y redes.
 *
 * <p>Estaba escrito a mano en cuatro sitios —pie, canales de atención, cabecera y
 * chat— y cada uno daba un teléfono distinto. Es una sola fila, la {@link #UNICA}.
 */
@Entity
@Table(schema = "catalogo", name = "tienda")
@Getter
@Setter
@NoArgsConstructor
public class Tienda {

    /** La base no admite otra: hay una restricción que lo impide. */
    public static final Short UNICA = 1;

    @Id
    private Short id;

    @Column(nullable = false, length = 80)
    private String nombre;

    /** El titular de la portada. */
    @Column(nullable = false, length = 80)
    private String titular;

    /** La frase que acompaña al titular. */
    @Column(nullable = false, length = 300)
    private String presentacion;

    @Column(name = "portada_url", length = 1000)
    private String portadaUrl;

    /** «¿Quiénes somos?». Admite varios párrafos. */
    @Column(length = 2000)
    private String descripcion;

    /** Plazos y cobertura. El precio no va aquí: sale de la tarifa que se cobra. */
    @Column(name = "informacion_envio", length = 500)
    private String informacionEnvio;

    @Column(length = 40)
    private String telefono;

    /** Solo dígitos y con código de país, como lo pide wa.me. */
    @Column(length = 15)
    private String whatsapp;

    @Column(length = 150)
    private String correo;

    @Column(length = 160)
    private String horario;

    /** Solo las que existen: una red sin enlace no se enseña. */
    @ElementCollection
    @CollectionTable(schema = "catalogo", name = "tienda_red",
            joinColumns = @JoinColumn(name = "tienda_id"))
    @MapKeyColumn(name = "red", length = 20)
    @MapKeyEnumerated(EnumType.STRING)
    @Column(name = "url", nullable = false, length = 300)
    private Map<RedSocial, String> redes = new EnumMap<>(RedSocial.class);
}
