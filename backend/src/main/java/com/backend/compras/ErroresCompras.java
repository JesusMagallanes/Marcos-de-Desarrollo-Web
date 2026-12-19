package com.backend.compras;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** En compras, una IllegalStateException es una transición de estado no permitida. */
@RestControllerAdvice(basePackageClasses = ErroresCompras.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ErroresCompras {

    @ExceptionHandler(IllegalStateException.class)
    ProblemDetail estadoInvalido(IllegalStateException ex) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problema.setTitle("Operación no válida");
        return problema;
    }
}
