package com.backend.catalogo;

import java.math.BigDecimal;
import java.util.List;

/**
 * Cuánto cuesta el envío y cómo se puede pagar, para que el chat lo cuente.
 *
 * <p>La implementa {@code compras}, que es quien lo cobra; ver
 * {@link ComprasDelCliente} para el porqué de la interfaz.
 */
public interface CondicionesDeCompra {

    /** Desde qué importe el envío es gratis. */
    BigDecimal envioGratisDesde();

    /** Lo que cuesta por debajo de ese importe. */
    BigDecimal costoDeEnvio();

    List<MedioDePago> mediosDePago();

    record MedioDePago(String nombre, String descripcion) {
    }
}
