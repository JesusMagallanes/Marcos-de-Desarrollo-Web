package com.backend.compras.envio;

public enum EstadoEnvio {
    PENDIENTE,
    EN_TRANSITO,
    ENTREGADO,
    /** La tienda no lo va a enviar. Lo decide la tienda madre, que devuelve el dinero. */
    CANCELADO;

    /** Transiciones permitidas; evita saltar de ENTREGADO a PENDIENTE. */
    public boolean puedePasarA(EstadoEnvio siguiente) {
        return switch (this) {
            case PENDIENTE -> siguiente == EN_TRANSITO || siguiente == CANCELADO;
            case EN_TRANSITO -> siguiente == ENTREGADO || siguiente == CANCELADO;
            case ENTREGADO, CANCELADO -> false;
        };
    }
}
