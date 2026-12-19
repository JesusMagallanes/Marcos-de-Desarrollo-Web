package com.backend.usuarios;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.backend.shared.metricas.MetricasSeguridad;

import lombok.RequiredArgsConstructor;

/** En usuarios, una IllegalArgumentException es una regla de los DTO (p. ej. rol sin permisos). */
@RestControllerAdvice(basePackageClasses = ErroresUsuarios.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
public class ErroresUsuarios {

    private final MetricasSeguridad metricas;

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail argumentoInvalido(IllegalArgumentException ex) {
        metricas.entradaRechazada("regla");
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problema.setTitle("Datos inválidos");
        return problema;
    }
}
