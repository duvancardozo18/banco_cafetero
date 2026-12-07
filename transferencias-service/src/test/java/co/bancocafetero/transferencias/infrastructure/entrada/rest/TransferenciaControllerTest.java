package co.bancocafetero.transferencias.infrastructure.entrada.rest;

import co.bancocafetero.transferencias.application.casouso.ConsultarSaldoUseCase;
import co.bancocafetero.transferencias.application.casouso.ConsultarTransferenciaUseCase;
import co.bancocafetero.transferencias.application.casouso.RealizarTransferenciaUseCase;
import co.bancocafetero.transferencias.application.dto.SaldoCuenta;
import co.bancocafetero.transferencias.application.dto.SolicitudTransferencia;
import co.bancocafetero.transferencias.application.puerto.RedInterbancariaNoDisponibleException;
import co.bancocafetero.transferencias.domain.excepcion.AccesoDenegadoException;
import co.bancocafetero.transferencias.domain.excepcion.CodigoRechazo;
import co.bancocafetero.transferencias.domain.excepcion.RechazoTransferenciaException;
import co.bancocafetero.transferencias.domain.excepcion.RecursoNoEncontradoException;
import co.bancocafetero.transferencias.domain.modelo.Debito;
import co.bancocafetero.transferencias.domain.modelo.Transferencia;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.IdempotencyKey;
import co.bancocafetero.transferencias.domain.valor.MontoTransferencia;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import co.bancocafetero.transferencias.domain.valor.Pesos;
import co.bancocafetero.transferencias.domain.valor.ReferenciaRii;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@WebFluxTest(controllers = {TransferenciaController.class, CuentaController.class})
class TransferenciaControllerTest {

    private static final String CLIENTE = "CC 1094887123";
    private static final Instant CREADA = Instant.parse("2026-11-30T18:00:00Z");

    @Autowired
    private WebTestClient web;
    @MockitoBean
    private RealizarTransferenciaUseCase realizar;
    @MockitoBean
    private ConsultarTransferenciaUseCase consultar;
    @MockitoBean
    private ConsultarSaldoUseCase consultarSaldo;

    private static Transferencia transferencia() {
        return Transferencia.nueva("TR-1", new IdempotencyKey(UUID.randomUUID()), "h", Documento.de(CLIENTE),
                NumeroCuenta.de("0012-3456-7801"), "B-01",
                new Debito(MontoTransferencia.reconstruir(1_000_000), Pesos.de(2_276), Pesos.CERO), "arriendo",
                ReferenciaRii.generar(LocalDate.of(2026, 11, 30), 1001), CREADA);
    }

    private WebTestClient.RequestHeadersSpec<?> post(String cuerpo) {
        return web.post().uri("/v1/transferencias")
                .header(Encabezados.DOCUMENTO_CLIENTE, CLIENTE)
                .header(Encabezados.IDEMPOTENCY_KEY, "123e4567-e89b-12d3-a456-426614174000")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(cuerpo);
    }

    private static final String CUERPO =
            "{\"cuentaOrigen\":\"0012-3456-7801\",\"beneficiarioId\":\"B-01\",\"monto\":1000000,\"descripcion\":\"arriendo\"}";

    @Test
    void exitosaResponde201ConLosCamposDelContrato() {
        when(realizar.ejecutar(any())).thenReturn(Mono.just(transferencia().confirmar(CREADA)));

        post(CUERPO).exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.id").isEqualTo("TR-1")
                .jsonPath("$.estado").isEqualTo("EXITOSA")
                .jsonPath("$.monto").isEqualTo(1_000_000)
                .jsonPath("$.gmf").isEqualTo(2_276)
                .jsonPath("$.totalDebitado").isEqualTo(1_002_276)
                .jsonPath("$.referenciaRii").isEqualTo("BCS20261130000001001")
                .jsonPath("$.creada").isEqualTo("2026-11-30T18:00:00Z");

        ArgumentCaptor<SolicitudTransferencia> captor = ArgumentCaptor.forClass(SolicitudTransferencia.class);
        verify(realizar).ejecutar(captor.capture());
        assertThat(captor.getValue().cliente()).isEqualTo(Documento.de(CLIENTE));
        assertThat(captor.getValue().monto()).isEqualByComparingTo(BigDecimal.valueOf(1_000_000));
    }

    @Test
    void enVerificacionResponde202() {
        when(realizar.ejecutar(any()))
                .thenReturn(Mono.just(transferencia().marcarEnVerificacion(CREADA, Duration.ofSeconds(5))));

        post(CUERPO).exchange().expectStatus().isAccepted().expectBody().jsonPath("$.estado").isEqualTo("EN_VERIFICACION");
    }

    @Test
    void rechazoDeNegocioResponde422ConCodigo() {
        when(realizar.ejecutar(any()))
                .thenReturn(Mono.error(new RechazoTransferenciaException(CodigoRechazo.TOPE_DIARIO_EXCEDIDO)));

        post(CUERPO).exchange()
                .expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.codigo").isEqualTo("TOPE_DIARIO_EXCEDIDO");
    }

    @Test
    void cuentaAjenaResponde403() {
        when(realizar.ejecutar(any())).thenReturn(Mono.error(new AccesoDenegadoException()));

        post(CUERPO).exchange().expectStatus().isForbidden();
    }

    @Test
    void riiCaidaResponde503ConRetryAfter() {
        when(realizar.ejecutar(any())).thenReturn(Mono.error(new RedInterbancariaNoDisponibleException()));

        post(CUERPO).exchange()
                .expectStatus().isEqualTo(503)
                .expectHeader().valueEquals("Retry-After", "30");
    }

    @Test
    void sinIdempotencyKeyResponde400() {
        web.post().uri("/v1/transferencias")
                .header(Encabezados.DOCUMENTO_CLIENTE, CLIENTE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(CUERPO)
                .exchange()
                .expectStatus().isBadRequest();
    }

    @Test
    void idempotencyKeyQueNoEsUuidResponde400() {
        web.post().uri("/v1/transferencias")
                .header(Encabezados.DOCUMENTO_CLIENTE, CLIENTE)
                .header(Encabezados.IDEMPOTENCY_KEY, "abc")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(CUERPO)
                .exchange()
                .expectStatus().isBadRequest();
    }

    @Test
    void descripcionDeMasDe60CaracteresResponde400() {
        String cuerpo = CUERPO.replace("arriendo", "x".repeat(61));
        post(cuerpo).exchange().expectStatus().isBadRequest();
    }

    @Test
    void elMensajeDeErrorNoRepiteLaCuentaNiElDocumento() {
        when(realizar.ejecutar(any())).thenReturn(Mono.error(new AccesoDenegadoException()));

        String cuerpo = post(CUERPO).exchange().expectBody(String.class).returnResult().getResponseBody();
        assertThat(cuerpo).doesNotContain("0012-3456-7801").doesNotContain("1094887123");
    }

    @Test
    void transferenciaInexistenteResponde404() {
        when(consultar.ejecutar(eq("TR-9"), any())).thenReturn(Mono.error(new RecursoNoEncontradoException("Transferencia")));

        web.get().uri("/v1/transferencias/TR-9").header(Encabezados.DOCUMENTO_CLIENTE, CLIENTE)
                .exchange().expectStatus().isNotFound();
    }

    @Test
    void saldoResponde200ConLosCamposDelContrato() {
        when(consultarSaldo.ejecutar(any(), any())).thenReturn(Mono.just(new SaldoCuenta(
                Pesos.de(30_000_000), Pesos.CERO, Pesos.de(18_500_000), Pesos.de(1_500_000))));

        web.get().uri("/v1/cuentas/0012-3456-7803/saldo").header(Encabezados.DOCUMENTO_CLIENTE, "CC 1094901222")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.saldoDisponible").isEqualTo(30_000_000)
                .jsonPath("$.cupoExentoRestanteMes").isEqualTo(0)
                .jsonPath("$.montoTransferidoHoy").isEqualTo(18_500_000)
                .jsonPath("$.topeRestanteHoy").isEqualTo(1_500_000);
    }
}
