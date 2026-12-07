package co.bancocafetero.transferencias.infrastructure.persistencia;

import co.bancocafetero.transferencias.application.casouso.RealizarTransferenciaUseCase;
import co.bancocafetero.transferencias.application.dto.SolicitudTransferencia;
import co.bancocafetero.transferencias.application.puerto.AcumuladoDiarioRepositorio;
import co.bancocafetero.transferencias.application.puerto.CuentaRepositorio;
import co.bancocafetero.transferencias.application.puerto.IdempotenciaDuplicadaException;
import co.bancocafetero.transferencias.application.puerto.RedInterbancaria;
import co.bancocafetero.transferencias.application.puerto.TransferenciaRepositorio;
import co.bancocafetero.transferencias.domain.modelo.EstadoTransferencia;
import co.bancocafetero.transferencias.domain.modelo.RespuestaRii;
import co.bancocafetero.transferencias.domain.modelo.Transferencia;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.IdempotencyKey;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {"transferencias.reconciliacion.habilitada=false", "rii.api-key=clave-it"})
@ActiveProfiles("local")
class PersistenciaPostgresIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry r) {
        r.add("spring.r2dbc.url", () -> "r2dbc:postgresql://" + POSTGRES.getHost() + ":"
                + POSTGRES.getFirstMappedPort() + "/" + POSTGRES.getDatabaseName());
        r.add("spring.r2dbc.username", POSTGRES::getUsername);
        r.add("spring.r2dbc.password", POSTGRES::getPassword);
        r.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        r.add("spring.flyway.user", POSTGRES::getUsername);
        r.add("spring.flyway.password", POSTGRES::getPassword);
    }

    @MockitoBean
    private RedInterbancaria rii;
    @Autowired
    private RealizarTransferenciaUseCase realizar;
    @Autowired
    private TransferenciaRepositorio transferencias;
    @Autowired
    private CuentaRepositorio cuentas;
    @Autowired
    private AcumuladoDiarioRepositorio acumulados;

    @BeforeEach
    void riiAcepta() {
        when(rii.disponible()).thenReturn(true);
        when(rii.enviar(any())).thenReturn(Mono.just(new RespuestaRii.Aceptada()));
    }

    @Test
    void laSemillaDerivaElAcumuladoDiarioPorDiaColombiaSinRechazadas() {
        NumeroCuenta c7803 = NumeroCuenta.de("0012-3456-7803");
        assertThat(acumulados.obtener(c7803, LocalDate.of(2026, 11, 30)).block().valor()).isEqualTo(18_500_000);
        assertThat(acumulados.obtener(c7803, LocalDate.of(2026, 11, 29)).block().valor()).isEqualTo(4_000_000);
    }

    @Test
    void unaTransferenciaFinalNoSeVuelveAActualizar() {
        Transferencia t01 = transferencias.buscarPorId("T-01").block();
        assertThat(transferencias.actualizarSiNoEsFinal(t01.rechazar("X", Instant.now())).block()).isFalse();
    }

    @Test
    void elReclamoEntregaCadaPendienteUnaSolaVez() {
        Instant ahora = Instant.now();
        List<Transferencia> primera = transferencias.reclamarPendientes(ahora, ahora.plusSeconds(15), 100)
                .collectList().block();
        List<Transferencia> segunda = transferencias.reclamarPendientes(ahora, ahora.plusSeconds(15), 100)
                .collectList().block();

        assertThat(primera).extracting(Transferencia::id).contains("T-03");
        assertThat(segunda).extracting(Transferencia::id).doesNotContain("T-03");
    }

    @Test
    void diezReintentosConcurrentesConLaMismaClaveProducenUnSoloDebito() {
        long saldoAntes = cuentas.buscar(NumeroCuenta.de("0012-3456-7804")).block().saldoDisponible().valor();
        SolicitudTransferencia s = new SolicitudTransferencia(Documento.de("NIT 901234567"),
                new IdempotencyKey(UUID.randomUUID()), NumeroCuenta.de("0012-3456-7804"), "B-03",
                BigDecimal.valueOf(10_000), "concurrencia");

        List<Transferencia> resultados = Flux.range(0, 10)
                .flatMap(i -> realizar.ejecutar(s), 10)
                .collectList().block();

        assertThat(resultados).extracting(Transferencia::id).containsOnly(resultados.get(0).id());
        long saldoDespues = cuentas.buscar(NumeroCuenta.de("0012-3456-7804")).block().saldoDisponible().valor();
        assertThat(saldoAntes - saldoDespues).isEqualTo(10_040);
        assertThat(transferencias.buscarPorId(resultados.get(0).id()).block().estado())
                .isEqualTo(EstadoTransferencia.EXITOSA);
    }

    @Test
    void insertarDosVecesLaMismaClaveEsIdempotenciaDuplicada() {
        SolicitudTransferencia s = new SolicitudTransferencia(Documento.de("NIT 901234567"),
                new IdempotencyKey(UUID.randomUUID()), NumeroCuenta.de("0012-3456-7804"), "B-03",
                BigDecimal.valueOf(10_000), null);
        Transferencia t = realizar.ejecutar(s).block();
        Transferencia copia = new Transferencia(UUID.randomUUID().toString(), t.idempotencyKey(), t.huellaSolicitud(),
                t.documentoCliente(), t.cuentaOrigen(), t.beneficiarioId(), t.monto(), t.gmf(), null,
                EstadoTransferencia.EN_PROCESO, co.bancocafetero.transferencias.domain.valor.ReferenciaRii.generar(
                LocalDate.now(), 999_999_999L), null, t.creada(), t.creada(), 1, t.creada(), t.creada());

        StepVerifier.create(transferencias.insertar(copia)).expectError(IdempotenciaDuplicadaException.class).verify();
    }
}
