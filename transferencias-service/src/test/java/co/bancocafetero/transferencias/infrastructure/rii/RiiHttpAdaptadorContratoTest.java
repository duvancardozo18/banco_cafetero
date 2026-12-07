package co.bancocafetero.transferencias.infrastructure.rii;

import co.bancocafetero.transferencias.domain.modelo.OrdenRii;
import co.bancocafetero.transferencias.domain.modelo.RespuestaRii;
import co.bancocafetero.transferencias.domain.valor.CuentaExterna;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.MontoTransferencia;
import co.bancocafetero.transferencias.domain.valor.ReferenciaRii;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.test.StepVerifier;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;

class RiiHttpAdaptadorContratoTest {

    private static final String CLAVE = "clave-de-prueba";
    private static final ReferenciaRii REFERENCIA = ReferenciaRii.generar(LocalDate.of(2026, 11, 30), 191_877);
    private static final OrdenRii ORDEN = new OrdenRii(REFERENCIA, new CuentaExterna("1013", "33300445566"),
            Documento.de("CC 1088777666"), MontoTransferencia.reconstruir(850_000));

    private final ObjectMapper json = new ObjectMapper();
    private MockWebServer rii;
    private CircuitBreaker circuito;
    private RiiHttpAdaptador adaptador;

    @BeforeEach
    void iniciar() throws IOException {
        rii = new MockWebServer();
        rii.start();
        circuito = CircuitBreaker.of("rii-prueba", CircuitBreakerConfig.custom()
                .slidingWindowSize(4).minimumNumberOfCalls(4).failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofMinutes(1))
                .recordExceptions(TimeoutException.class, RiiHttpAdaptador.RiiErrorHttpException.class)
                .build());
        WebClient webClient = WebClient.builder().baseUrl("http://" + rii.getHostName() + ":" + rii.getPort()).build();
        adaptador = new RiiHttpAdaptador(webClient, new ProveedorClaveRii(CLAVE, null, null, Clock.systemUTC()),
                circuito, Duration.ofMillis(500), Duration.ofMillis(500));
    }

    @AfterEach
    void detener() throws IOException {
        rii.shutdown();
    }

    private static MockResponse json(int codigo, String cuerpo) {
        return new MockResponse().setResponseCode(codigo).setHeader("Content-Type", "application/json").setBody(cuerpo);
    }

    @Test
    @DisplayName("POST /rii/v2/ordenes: método, ruta, X-RII-Key y cuerpo exactos del contrato")
    void elEnvioCumpleElContrato() throws Exception {
        rii.enqueue(json(200, "{\"referencia\":\"" + REFERENCIA.valor() + "\",\"estado\":\"ACEPTADA\"}"));

        StepVerifier.create(adaptador.enviar(ORDEN)).expectNext(new RespuestaRii.Aceptada()).verifyComplete();

        RecordedRequest solicitud = rii.takeRequest(1, TimeUnit.SECONDS);
        assertThat(solicitud.getMethod()).isEqualTo("POST");
        assertThat(solicitud.getPath()).isEqualTo("/rii/v2/ordenes");
        assertThat(solicitud.getHeader("X-RII-Key")).isEqualTo(CLAVE);
        assertThat(solicitud.getHeader("Content-Type")).startsWith("application/json");

        JsonNode cuerpo = json.readTree(solicitud.getBody().readUtf8());
        assertThat(cuerpo.fieldNames()).toIterable().containsExactlyInAnyOrder(
                "referencia", "bancoDestino", "cuentaDestino", "documentoBeneficiario", "monto");
        assertThat(cuerpo.get("referencia").asText()).hasSize(20).isEqualTo("BCS20261130000191877");
        assertThat(cuerpo.get("bancoDestino").asText()).isEqualTo("1013");
        assertThat(cuerpo.get("cuentaDestino").asText()).isEqualTo("33300445566");
        assertThat(cuerpo.get("documentoBeneficiario").asText()).isEqualTo("CC 1088777666");
        assertThat(cuerpo.get("monto").isIntegralNumber()).isTrue();
        assertThat(cuerpo.get("monto").asLong()).isEqualTo(850_000);
    }

    @Test
    void doscientosRechazadaTraeElMotivo() {
        rii.enqueue(json(200, "{\"referencia\":\"x\",\"estado\":\"RECHAZADA\",\"motivo\":\"CUENTA_DESTINO_INACTIVA\"}"));

        StepVerifier.create(adaptador.enviar(ORDEN))
                .expectNext(new RespuestaRii.Rechazada("CUENTA_DESTINO_INACTIVA"))
                .verifyComplete();
    }

    @Test
    @DisplayName("409: la referencia ya se recibió hoy; vale el estado de la orden original")
    void conflictoDevuelveElEstadoDeLaOrdenOriginal() {
        rii.enqueue(json(409, "{\"referencia\":\"x\",\"estado\":\"ACEPTADA\"}"));

        StepVerifier.create(adaptador.enviar(ORDEN)).expectNext(new RespuestaRii.Aceptada()).verifyComplete();
    }

    @Test
    void mantenimiento503EsSinRespuesta() {
        rii.enqueue(new MockResponse().setResponseCode(503));

        StepVerifier.create(adaptador.enviar(ORDEN))
                .expectNext(new RespuestaRii.SinRespuesta("HTTP 503"))
                .verifyComplete();
    }

    @Test
    void unaRespuestaLentaSeCortaEnElTimeoutSinPropagarError() {
        rii.enqueue(json(200, "{\"estado\":\"ACEPTADA\"}").setHeadersDelay(3, TimeUnit.SECONDS));

        StepVerifier.create(adaptador.enviar(ORDEN))
                .expectNext(new RespuestaRii.SinRespuesta("timeout"))
                .verifyComplete();
    }

    @Test
    @DisplayName("GET /rii/v2/ordenes/{referencia}: 200 con estado")
    void laConsultaCumpleElContrato() throws Exception {
        rii.enqueue(json(200, "{\"referencia\":\"" + REFERENCIA.valor() + "\",\"estado\":\"ACEPTADA\"}"));

        StepVerifier.create(adaptador.consultar(REFERENCIA)).expectNext(new RespuestaRii.Aceptada()).verifyComplete();

        RecordedRequest solicitud = rii.takeRequest(1, TimeUnit.SECONDS);
        assertThat(solicitud.getMethod()).isEqualTo("GET");
        assertThat(solicitud.getPath()).isEqualTo("/rii/v2/ordenes/BCS20261130000191877");
        assertThat(solicitud.getHeader("X-RII-Key")).isEqualTo(CLAVE);
    }

    @Test
    void laConsulta404EsNoRecibidaYNoCuentaComoFalla() {
        for (int i = 0; i < 4; i++) {
            rii.enqueue(new MockResponse().setResponseCode(404));
            StepVerifier.create(adaptador.consultar(REFERENCIA)).expectNext(new RespuestaRii.NoRecibida()).verifyComplete();
        }
        assertThat(adaptador.disponible()).isTrue();
    }

    @Test
    @DisplayName("Con fallas repetidas se abre el circuito: no se llama a la RII y el servicio deja de debitar")
    void elCircuitoSeAbreConFallasRepetidas() {
        for (int i = 0; i < 4; i++) {
            rii.enqueue(new MockResponse().setResponseCode(503));
            adaptador.enviar(ORDEN).block();
        }

        assertThat(adaptador.disponible()).isFalse();
        StepVerifier.create(adaptador.enviar(ORDEN))
                .expectNext(new RespuestaRii.SinRespuesta("circuito abierto"))
                .verifyComplete();
        assertThat(rii.getRequestCount()).isEqualTo(4);
    }
}
