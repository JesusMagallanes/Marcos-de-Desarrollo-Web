package com.backend.shared.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Firma y verificación de los JWT. El módulo `usuarios` los emite. */
@ConfigurationProperties(prefix = "seguridad.jwt")
public record JwtProperties(
        String secreto,
        String emisor,
        String audiencia,
        long expiracionCliente,
        long expiracionEmpleado,
        long expiracionAdministrador,
        long expiracionRefresh) {
}
