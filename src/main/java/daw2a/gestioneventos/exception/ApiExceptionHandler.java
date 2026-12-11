package daw2a.gestioneventos.exception;

import daw2a.gestioneventos.dto.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;
import java.util.stream.Collectors;

/**
 * Convierte las excepciones de la API en la respuesta JSON {@link ApiError}.
 *
 * <p>Los 401/403 que nacen dentro de la cadena de filtros de seguridad no
 * llegan hasta aquí: los pinta {@code SecurityConfig} con el mismo formato,
 * para que el cliente siempre vea el mismo cuerpo de error.</p>
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(EventoNoEncontradoException.class)
    public ResponseEntity<ApiError> handleEventoNoEncontrado(
            EventoNoEncontradoException ex,
            HttpServletRequest request) {
        return responder(HttpStatus.NOT_FOUND, ex.getMessage(), request);
    }

    @ExceptionHandler(OrganizadorNotFoundException.class)
    public ResponseEntity<ApiError> handleOrganizadorNoEncontrado(
            OrganizadorNotFoundException ex,
            HttpServletRequest request) {
        return responder(HttpStatus.NOT_FOUND, ex.getMessage(), request);
    }

    @ExceptionHandler(EventoDuplicadoException.class)
    public ResponseEntity<ApiError> handleEventoDuplicado(
            EventoDuplicadoException ex,
            HttpServletRequest request) {
        return responder(HttpStatus.CONFLICT, ex.getMessage(), request);
    }

    @ExceptionHandler(UsuarioDuplicadoException.class)
    public ResponseEntity<ApiError> handleUsuarioDuplicado(
            UsuarioDuplicadoException ex,
            HttpServletRequest request) {
        return responder(HttpStatus.CONFLICT, ex.getMessage(), request);
    }

    /** 400: el body no cumple las restricciones de los DTO ({@code @Valid}). */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidacion(
            MethodArgumentNotValidException ex,
            HttpServletRequest request) {

        String detalle = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .sorted()
                .collect(Collectors.joining("; "));

        return responder(HttpStatus.BAD_REQUEST,
                "Datos de entrada no válidos → " + detalle, request);
    }

    /** 401: credenciales incorrectas o sesión sin autenticar. */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiError> handleAutenticacion(
            AuthenticationException ex,
            HttpServletRequest request) {
        return responder(HttpStatus.UNAUTHORIZED,
                "No se ha podido autenticar: " + ex.getMessage(), request);
    }

    /** 403: usuario autenticado sin permiso para la operación. */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccesoDenegado(
            AccessDeniedException ex,
            HttpServletRequest request) {
        return responder(HttpStatus.FORBIDDEN,
                "Tu rol no tiene permiso para realizar esta operación", request);
    }

    private ResponseEntity<ApiError> responder(HttpStatus status, String mensaje, HttpServletRequest request) {
        ApiError error = ApiError.builder()
                .timestamp(LocalDateTime.now())
                .status(status.value())
                .error(status.getReasonPhrase())
                .message(mensaje)
                .path(request.getRequestURI())
                .build();
        return ResponseEntity.status(status).body(error);
    }
}
