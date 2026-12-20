package com.backend.catalogo.tienda;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(schema = "catalogo", name = "pregunta_frecuente")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PreguntaFrecuente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String pregunta;

    @Column(nullable = false, length = 2000)
    private String respuesta;

    @Column(nullable = false)
    private Integer posicion;

    /** Sin publicar, solo se ve en el panel. */
    @Column(nullable = false)
    private Boolean publicada;
}
