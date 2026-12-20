package com.backend.usuarios.colaborador;

/**
 * Lo que pasa en el catálogo cuando se aprueba a un vendedor: se le abre su tienda.
 *
 * <p>La interfaz es de este módulo y la implementa {@code catalogo}, para que
 * {@code usuarios} no dependa de él.
 */
public interface AperturaDeTienda {

    /** No hace nada si ya tiene una. Se une a la transacción de quien llama. */
    void abrir(Long usuarioId, String nombreComercial);
}
