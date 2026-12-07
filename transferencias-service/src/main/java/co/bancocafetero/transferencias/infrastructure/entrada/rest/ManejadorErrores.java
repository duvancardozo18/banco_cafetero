package co.bancocafetero.transferencias.infrastructure.entrada.rest;

import co.bancocafetero.transferencias.application.puerto.RedInterbancariaNoDisponibleException;
import co.bancocafetero.transferencias.domain.excepcion.AccesoDenegadoException;
import co.bancocafetero.transferencias.domain.excepcion.ConflictoIdempotenciaException;
import co.bancocafetero.transferencias.domain.excepcion.RechazoTransferenciaException;
import co.bancocafetero.transferencias.domain.excepcion.RecursoNoEncontradoException;
import co.bancocafetero.transferencias.domain.excepcion.SolicitudInvalidaException;
import co.bancocafetero.transferencias.infrastructure.entrada.rest.dto.ErrorResponse;
import co.bancocafetero.transferencias.infrastructure.log.SaneadorDatosSensibles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.server.ServerWebInputException;

@RestControllerAdvice
public class ManejadorErrores {

    private static final Logger log = LoggerFactory.getLogger(ManejadorErrores.class);

    @ExceptionHandler(RechazoTransferenciaException.class)
    public ResponseEntity<ErrorResponse> rechazo(RechazoTransferenciaException e) {
        return respuesta(HttpStatus.UNPROCESSABLE_ENTITY, e.codigo().name(), "Transferencia rechazada");
    }

    @ExceptionHandler(AccesoDenegadoException.class)
    public ResponseEntity<ErrorResponse> accesoDenegado(AccesoDenegadoException e) {
        return respuesta(HttpStatus.FORBIDDEN, "ACCESO_DENEGADO", e.getMessage());
    }

    @ExceptionHandler(RecursoNoEncontradoException.class)
    public ResponseEntity<ErrorResponse> noEncontrado(RecursoNoEncontradoException e) {
        return respuesta(HttpStatus.NOT_FOUND, "NO_ENCONTRADO", e.getMessage());
    }

    @ExceptionHandler(ConflictoIdempotenciaException.class)
    public ResponseEntity<ErrorResponse> conflicto(ConflictoIdempotenciaException e) {
        return respuesta(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUTILIZADA", e.getMessage());
    }

    @ExceptionHandler(SolicitudInvalidaException.class)
    public ResponseEntity<ErrorResponse> solicitudInvalida(SolicitudInvalidaException e) {
        return respuesta(HttpStatus.BAD_REQUEST, "SOLICITUD_INVALIDA", e.getMessage());
    }

    @ExceptionHandler(WebExchangeBindException.class)
    public ResponseEntity<ErrorResponse> validacion(WebExchangeBindException e) {
        String campos = String.join(", ", e.getFieldErrors().stream().map(f -> f.getField()).distinct().toList());
        return respuesta(HttpStatus.BAD_REQUEST, "SOLICITUD_INVALIDA", "Campos inválidos: " + campos);
    }

    @ExceptionHandler(ServerWebInputException.class)
    public ResponseEntity<ErrorResponse> entradaInvalida(ServerWebInputException e) {
        return respuesta(HttpStatus.BAD_REQUEST, "SOLICITUD_INVALIDA", "Encabezados o cuerpo inválidos");
    }

    @ExceptionHandler(RedInterbancariaNoDisponibleException.class)
    public ResponseEntity<ErrorResponse> riiNoDisponible(RedInterbancariaNoDisponibleException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, "30")
                .body(new ErrorResponse("RII_NO_DISPONIBLE", e.getMessage()));
    }

    @ExceptionHandler({DataAccessResourceFailureException.class, TransientDataAccessException.class})
    public ResponseEntity<ErrorResponse> baseDeDatosNoDisponible(RuntimeException e) {
        log.error("base de datos no disponible: {}", e.getClass().getSimpleName());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, "1")
                .body(new ErrorResponse("SERVICIO_OCUPADO", "Intente de nuevo"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> inesperado(Exception e) {
        log.error("error inesperado {}: {}", e.getClass().getSimpleName(), SaneadorDatosSensibles.sanear(e.getMessage()));
        return respuesta(HttpStatus.INTERNAL_SERVER_ERROR, "ERROR_INTERNO", "Error interno");
    }

    private static ResponseEntity<ErrorResponse> respuesta(HttpStatus estado, String codigo, String mensaje) {
        return ResponseEntity.status(estado).body(new ErrorResponse(codigo, mensaje));
    }
}
