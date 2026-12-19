package com.backend.shared.error;

import java.util.HashMap;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.backend.shared.metricas.MetricasSeguridad;

import jakarta.validation.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Un único formato de error (RFC 7807) para toda la aplicación.
 *
 * <p>Aquí no se traducen {@code IllegalStateException} ni
 * {@code IllegalArgumentException}: las lanzan también Spring, Hibernate y los
 * almacenes de ficheros, con rutas y detalles internos en el mensaje. Los módulos
 * que las usan como regla de negocio tienen su propio manejador, limitado a su
 * paquete: {@code ErroresCompras} y {@code ErroresUsuarios}.
 */
@RestControllerAdvice
@RequiredArgsConstructor
@Slf4j
public class GlobalExceptionHandler {

    private final MetricasSeguridad metricas;

    /* ── Errores de negocio ── */

    @ExceptionHandler(RecursoNoEncontradoException.class)
    ProblemDetail noEncontrado(RecursoNoEncontradoException ex) {
        return construir(HttpStatus.NOT_FOUND, "Recurso no encontrado", ex.getMessage());
    }

    @ExceptionHandler(ConflictoException.class)
    ProblemDetail conflicto(ConflictoException ex) {
        return construir(HttpStatus.CONFLICT, "Conflicto", ex.getMessage());
    }

    /**
     * Cupo por comprador agotado. Lleva `Retry-After` porque un 429 sin él le
     * dice al cliente que espere pero no cuánto, y entonces reintenta enseguida.
     */
    @ExceptionHandler(DemasiadasPeticionesException.class)
    ResponseEntity<ProblemDetail> demasiadasPeticiones(DemasiadasPeticionesException ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.segundosParaReintentar()))
                .body(construir(HttpStatus.TOO_MANY_REQUESTS, "Demasiadas peticiones", ex.getMessage()));
    }

    /* ── Validación de entrada (A03) ── */

    /**
     * Reglas que no puede expresar una anotación: las que cruzan campos o las
     * que dependen del contenido real de un fichero.
     */
    @ExceptionHandler(DatosInvalidosException.class)
    ProblemDetail datosInvalidos(DatosInvalidosException ex) {
        return construir(HttpStatus.BAD_REQUEST, "Datos inválidos", ex.getMessage());
    }

    /**
     * Fichero por encima del tope. Sin este manejador caía en el genérico y
     * salía un 500: el usuario leía "error interno" cuando lo único que pasa es
     * que su foto pesa demasiado y solo tiene que mandarla más pequeña.
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ProblemDetail ficheroDemasiadoGrande(MaxUploadSizeExceededException ex) {
        metricas.entradaRechazada("tamano");
        return construir(HttpStatus.PAYLOAD_TOO_LARGE, "Archivo demasiado grande",
                "El archivo supera el máximo permitido de 5 MB");
    }

    /** Cuerpo inválido: se devuelve el detalle por campo, que es seguro y útil. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validacionCuerpo(MethodArgumentNotValidException ex) {
        metricas.entradaRechazada("cuerpo");

        Map<String, String> errores = new HashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(e -> errores.put(e.getField(), e.getDefaultMessage()));

        ProblemDetail problema = construir(HttpStatus.BAD_REQUEST, "Datos inválidos",
                "Revisa los campos del formulario");
        problema.setProperty("errores", errores);
        return problema;
    }

    /** Parámetro o variable de ruta fuera de los límites de `Limites`. */
    @ExceptionHandler(ConstraintViolationException.class)
    ProblemDetail validacionParametro(ConstraintViolationException ex) {
        metricas.entradaRechazada("parametro");

        Map<String, String> errores = new HashMap<>();
        ex.getConstraintViolations().forEach(v -> {
            String campo = v.getPropertyPath().toString();
            errores.put(campo.substring(campo.lastIndexOf('.') + 1), v.getMessage());
        });

        ProblemDetail problema = construir(HttpStatus.BAD_REQUEST, "Parámetros inválidos",
                "Revisa los parámetros de la petición");
        problema.setProperty("errores", errores);
        return problema;
    }

    /** JSON malformado. No se devuelve el mensaje de Jackson: expone la estructura. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail cuerpoIlegible(HttpMessageNotReadableException ex) {
        metricas.entradaRechazada("json");
        log.debug("Cuerpo ilegible: {}", ex.getMessage());
        return construir(HttpStatus.BAD_REQUEST, "Solicitud inválida",
                "El cuerpo de la petición no es un JSON válido");
    }

    /** `/api/productos/abc` en vez de un número. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail tipoIncorrecto(MethodArgumentTypeMismatchException ex) {
        metricas.entradaRechazada("tipo");
        return construir(HttpStatus.BAD_REQUEST, "Solicitud inválida",
                "El parámetro '" + ex.getName() + "' no tiene el formato esperado");
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    ProblemDetail parametroFaltante(MissingServletRequestParameterException ex) {
        metricas.entradaRechazada("parametro_faltante");
        return construir(HttpStatus.BAD_REQUEST, "Solicitud inválida",
                "Falta el parámetro '" + ex.getParameterName() + "'");
    }

    /* ── Seguridad (A01) ── */

    @ExceptionHandler(AuthorizationDeniedException.class)
    ProblemDetail accesoDenegado(AuthorizationDeniedException ex) {
        metricas.accesoDenegado("api");
        return construir(HttpStatus.FORBIDDEN, "Acceso denegado",
                "No tienes permiso para esta operación");
    }

    /** Credenciales incorrectas. */
    @ExceptionHandler(BadCredentialsException.class)
    ProblemDetail credenciales(BadCredentialsException ex) {
        return construir(HttpStatus.UNAUTHORIZED, "No autorizado",
                "Correo o contraseña incorrectos");
    }

    @ExceptionHandler(AuthenticationException.class)
    ProblemDetail noAutenticado(AuthenticationException ex) {
        metricas.tokenInvalido("rechazado");
        return construir(HttpStatus.UNAUTHORIZED, "No autorizado",
                "Necesitas iniciar sesión para esta operación");
    }

    /* ── Infraestructura ── */

    /** MercadoPago no respondió o no está configurado. */
    @ExceptionHandler(ServicioNoDisponibleException.class)
    ProblemDetail servicioCaido(ServicioNoDisponibleException ex) {
        return construir(HttpStatus.SERVICE_UNAVAILABLE, "Servicio no disponible", ex.getMessage());
    }

    /** Dos operaciones sobre la misma saga o el mismo producto a la vez. */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail conflictoConcurrencia(ObjectOptimisticLockingFailureException ex) {
        log.warn("Conflicto de concurrencia: {}", ex.getMessage());
        return construir(HttpStatus.CONFLICT, "Conflicto",
                "Otra operación modificó estos datos al mismo tiempo. Vuelve a intentarlo.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail integridad(DataIntegrityViolationException ex) {
        // El mensaje de Postgres nombra tablas y restricciones: solo al registro.
        log.warn("Violación de integridad: {}", ex.getMostSpecificCause().getMessage());
        return construir(HttpStatus.CONFLICT, "Conflicto",
                "No se puede completar: el registro tiene elementos asociados");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ProblemDetail rutaNoEncontrada(NoResourceFoundException ex) {
        return construir(HttpStatus.NOT_FOUND, "No encontrado", "La ruta solicitada no existe");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ProblemDetail metodoNoPermitido(HttpRequestMethodNotSupportedException ex) {
        return construir(HttpStatus.METHOD_NOT_ALLOWED, "Método no permitido",
                "Ese método no está permitido en esta ruta");
    }

    /** Red de seguridad: cualquier fallo no previsto sale genérico. */
    @ExceptionHandler(Exception.class)
    ProblemDetail inesperado(Exception ex) {
        log.error("Error no controlado", ex);
        return construir(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno",
                "Ocurrió un error inesperado");
    }

    private ProblemDetail construir(HttpStatus estado, String titulo, String detalle) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(estado, detalle);
        problema.setTitle(titulo);
        return problema;
    }
}
