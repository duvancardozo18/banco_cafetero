package co.bancocafetero.transferencias.infrastructure.rii;

import co.bancocafetero.transferencias.application.puerto.RedInterbancaria;
import co.bancocafetero.transferencias.domain.modelo.OrdenRii;
import co.bancocafetero.transferencias.domain.modelo.RespuestaRii;
import co.bancocafetero.transferencias.domain.valor.ReferenciaRii;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.reactor.circuitbreaker.operator.CircuitBreakerOperator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.concurrent.TimeoutException;

public class RiiHttpAdaptador implements RedInterbancaria {

    static final String ENCABEZADO_CLAVE = "X-RII-Key";
    static final String RUTA_ORDENES = "/rii/v2/ordenes";
    private static final Logger log = LoggerFactory.getLogger(RiiHttpAdaptador.class);

    private final WebClient webClient;
    private final ProveedorClaveRii clave;
    private final CircuitBreaker circuito;
    private final Duration timeoutEnvio;
    private final Duration timeoutConsulta;

    public RiiHttpAdaptador(WebClient webClient, ProveedorClaveRii clave, CircuitBreaker circuito,
                            Duration timeoutEnvio, Duration timeoutConsulta) {
        this.webClient = webClient;
        this.clave = clave;
        this.circuito = circuito;
        this.timeoutEnvio = timeoutEnvio;
        this.timeoutConsulta = timeoutConsulta;
    }

    @Override
    public Mono<RespuestaRii> enviar(OrdenRii orden) {
        OrdenRiiRequest cuerpo = new OrdenRiiRequest(
                orden.referencia().valor(),
                orden.destino().banco(),
                orden.destino().numero(),
                orden.documentoBeneficiario().valor(),
                orden.monto().valor());
        return webClient.post()
                .uri(RUTA_ORDENES)
                .header(ENCABEZADO_CLAVE, clave.claveActual())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(cuerpo)
                .exchangeToMono(this::interpretarEnvio)
                .timeout(timeoutEnvio)
                .transformDeferred(CircuitBreakerOperator.of(circuito))
                .onErrorResume(e -> Mono.just(sinRespuesta("envio", orden.referencia(), e)));
    }

    @Override
    public Mono<RespuestaRii> consultar(ReferenciaRii referencia) {
        return webClient.get()
                .uri(RUTA_ORDENES + "/{referencia}", referencia.valor())
                .header(ENCABEZADO_CLAVE, clave.claveActual())
                .exchangeToMono(this::interpretarConsulta)
                .timeout(timeoutConsulta)
                .transformDeferred(CircuitBreakerOperator.of(circuito))
                .onErrorResume(e -> Mono.just(sinRespuesta("consulta", referencia, e)));
    }

    @Override
    public boolean disponible() {
        CircuitBreaker.State estado = circuito.getState();
        return estado != CircuitBreaker.State.OPEN && estado != CircuitBreaker.State.FORCED_OPEN;
    }

    private Mono<RespuestaRii> interpretarEnvio(ClientResponse respuesta) {
        int estado = respuesta.statusCode().value();
        if (estado == 200 || estado == 409) {
            return respuesta.bodyToMono(OrdenRiiResponse.class).map(RiiHttpAdaptador::traducir);
        }
        return respuesta.releaseBody().then(Mono.error(new RiiErrorHttpException(estado)));
    }

    private Mono<RespuestaRii> interpretarConsulta(ClientResponse respuesta) {
        int estado = respuesta.statusCode().value();
        if (estado == 200) {
            return respuesta.bodyToMono(OrdenRiiResponse.class).map(RiiHttpAdaptador::traducir);
        }
        if (estado == 404) {
            return respuesta.releaseBody().thenReturn(new RespuestaRii.NoRecibida());
        }
        return respuesta.releaseBody().then(Mono.error(new RiiErrorHttpException(estado)));
    }

    static RespuestaRii traducir(OrdenRiiResponse cuerpo) {
        if (cuerpo == null || cuerpo.estado() == null) {
            return new RespuestaRii.SinRespuesta("respuesta sin estado");
        }
        return switch (cuerpo.estado()) {
            case "ACEPTADA" -> new RespuestaRii.Aceptada();
            case "RECHAZADA" -> new RespuestaRii.Rechazada(cuerpo.motivo() == null ? "RECHAZADA_POR_RII" : cuerpo.motivo());
            default -> new RespuestaRii.SinRespuesta("estado desconocido");
        };
    }

    private RespuestaRii sinRespuesta(String operacion, ReferenciaRii referencia, Throwable e) {
        String causa = switch (e) {
            case TimeoutException t -> "timeout";
            case CallNotPermittedException c -> "circuito abierto";
            case RiiErrorHttpException h -> "HTTP " + h.estado();
            default -> e.getClass().getSimpleName();
        };
        log.warn("rii {} sin respuesta definitiva ref={} causa={}", operacion, referencia, causa);
        return new RespuestaRii.SinRespuesta(causa);
    }

    static final class RiiErrorHttpException extends RuntimeException {
        private final int estado;

        RiiErrorHttpException(int estado) {
            super("RII respondió HTTP " + estado, null, false, false);
            this.estado = estado;
        }

        int estado() {
            return estado;
        }
    }
}
