package co.bancocafetero.transferencias.application.casouso;

import co.bancocafetero.transferencias.application.fakes.Escenario;
import co.bancocafetero.transferencias.domain.modelo.Debito;
import co.bancocafetero.transferencias.domain.modelo.EstadoTransferencia;
import co.bancocafetero.transferencias.domain.modelo.RespuestaRii;
import co.bancocafetero.transferencias.domain.modelo.Transferencia;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.IdempotencyKey;
import co.bancocafetero.transferencias.domain.valor.MontoTransferencia;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import co.bancocafetero.transferencias.domain.valor.Pesos;
import co.bancocafetero.transferencias.domain.valor.ReferenciaRii;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ReconciliarTransferenciasUseCaseTest {

    private final Escenario e = new Escenario();

    private Transferencia crearEnVerificacion() {
        e.rii.responderEnvio(new RespuestaRii.SinRespuesta("timeout"));
        Transferencia t = e.realizar.ejecutar(e.solicitud("NIT 901234567", "0012-3456-7804", "B-03", 1_000_000)).block();
        assertThat(t.estado()).isEqualTo(EstadoTransferencia.EN_VERIFICACION);
        return t;
    }

    private Transferencia estado(Transferencia t) {
        return e.transferencias.obtener(t.id());
    }

    @Test
    @DisplayName("Mismo día: reenvía la MISMA referencia; el 409 con estado ACEPTADA la deja EXITOSA")
    void reenviaLaMismaReferenciaYResuelveConEl409() {
        Transferencia t = crearEnVerificacion();
        e.rii.responderEnvio(new RespuestaRii.Aceptada());

        e.reloj.avanzar(Duration.ofSeconds(5));
        e.reconciliar.ejecutarCiclo().block();

        assertThat(estado(t).estado()).isEqualTo(EstadoTransferencia.EXITOSA);
        assertThat(e.rii.enviadas).hasSize(2)
                .allSatisfy(orden -> assertThat(orden.referencia()).isEqualTo(t.referenciaRii()));
        assertThat(e.saldo("0012-3456-7804")).isEqualTo(250_000_000 - 1_004_000);
    }

    @Test
    @DisplayName("Sin ninguna respuesta de la RII, la transferencia llega sola a estado final antes de 5 minutos")
    void llegaAEstadoFinalAntesDeCincoMinutos() {
        Transferencia t = crearEnVerificacion();
        e.rii.respuestaFijaEnvio = new RespuestaRii.SinRespuesta("timeout");
        e.rii.respuestaFijaConsulta = new RespuestaRii.NoRecibida();
        Instant creada = t.creada();

        while (!estado(t).esFinal() && Duration.between(creada, e.reloj.instant()).toMinutes() < 10) {
            e.reloj.avanzar(Duration.ofSeconds(5));
            e.reconciliar.ejecutarCiclo().block();
        }

        Duration tiempoHastaEstadoFinal = Duration.between(creada, estado(t).actualizada());
        assertThat(estado(t).estado()).isEqualTo(EstadoTransferencia.RECHAZADA);
        assertThat(estado(t).motivoRechazo()).isEqualTo(ReconciliarTransferenciasUseCase.MOTIVO_NO_RECIBIDA);
        assertThat(tiempoHastaEstadoFinal).isLessThan(Duration.ofMinutes(5));
        assertThat(e.saldo("0012-3456-7804")).isEqualTo(250_000_000);
        assertThat(e.transferidoHoy("0012-3456-7804")).isEqualTo(15_000_000);
    }

    @Test
    @DisplayName("Un 404 recién reenviada NO se toma como 'no recibida' (la RII tarda 30 s en mostrarla)")
    void un404DentroDeLaVentanaDeVisibilidadNoRechaza() {
        Transferencia t = crearEnVerificacion();
        e.rii.respuestaFijaEnvio = new RespuestaRii.SinRespuesta("timeout");
        while (Duration.between(t.creada(), e.reloj.instant()).compareTo(Duration.ofMinutes(3)) < 0) {
            e.reloj.avanzar(Duration.ofSeconds(5));
            e.reconciliar.ejecutarCiclo().block();
        }
        Instant ultimoEnvio = estado(t).ultimoEnvioRii();
        e.rii.respuestaFijaConsulta = new RespuestaRii.NoRecibida();

        e.reloj.avanzar(Duration.ofSeconds(5));
        e.reconciliar.ejecutarCiclo().block();

        assertThat(Duration.between(ultimoEnvio, e.reloj.instant())).isLessThan(Duration.ofSeconds(60));
        assertThat(estado(t).estado()).isEqualTo(EstadoTransferencia.EN_VERIFICACION);
    }

    @Test
    @DisplayName("T-03 (semilla, fuera de la ventana de reenvío): solo se consulta; ACEPTADA -> EXITOSA sin reverso")
    void transferenciaAntiguaSoloSeConsulta() {
        e.rii.responderConsulta(new RespuestaRii.Aceptada());

        e.reconciliar.ejecutarCiclo().block();

        assertThat(e.transferencias.obtener("T-03").estado()).isEqualTo(EstadoTransferencia.EXITOSA);
        assertThat(e.rii.enviadas).isEmpty();
        assertThat(e.saldo("0012-3456-7803")).isEqualTo(30_000_000);
    }

    @Test
    @DisplayName("T-03 desconocida por la RII (404 definitivo): RECHAZADA y se devuelven 5.020.000")
    void transferenciaAntiguaDesconocidaSeRechazaConReverso() {
        e.reconciliar.ejecutarCiclo().block();

        assertThat(e.transferencias.obtener("T-03").estado()).isEqualTo(EstadoTransferencia.RECHAZADA);
        assertThat(e.saldo("0012-3456-7803")).isEqualTo(30_000_000 + 5_020_000);
        assertThat(e.transferidoHoy("0012-3456-7803")).isEqualTo(13_500_000);
    }

    @Test
    @DisplayName("Pasada la medianoche no se reenvía (la referencia es única solo por día): solo se consulta")
    void despuesDeMedianocheNoSeReenvia() {
        e.reloj.fijar(Instant.parse("2026-12-01T04:59:50Z"));
        Transferencia t = crearEnVerificacion();
        e.rii.respuestaFijaConsulta = new RespuestaRii.NoRecibida();

        e.reloj.avanzar(Duration.ofSeconds(15));
        e.reconciliar.ejecutarCiclo().block();
        assertThat(e.rii.enviadas).hasSize(1);
        assertThat(estado(t).estado()).isEqualTo(EstadoTransferencia.EN_VERIFICACION);

        e.reloj.avanzar(Duration.ofSeconds(60));
        e.reconciliar.ejecutarCiclo().block();
        assertThat(e.rii.enviadas).hasSize(1);
        assertThat(estado(t).estado()).isEqualTo(EstadoTransferencia.RECHAZADA);
    }

    @Test
    @DisplayName("EN_PROCESO huérfana (la instancia cayó después de reservar) se recupera")
    void recuperaTransferenciaHuerfanaEnProceso() {
        Instant hace40s = Escenario.AHORA.minusSeconds(40);
        Transferencia huerfana = Transferencia.nueva("TR-HUERFANA", new IdempotencyKey(UUID.randomUUID()), "h",
                Documento.de("NIT 901234567"), NumeroCuenta.de("0012-3456-7804"), "B-03",
                new Debito(MontoTransferencia.reconstruir(50_000), Pesos.de(200), Pesos.CERO), null,
                ReferenciaRii.generar(LocalDate.of(2026, 11, 30), 777), hace40s);
        e.transferencias.agregar(huerfana);

        e.reconciliar.ejecutarCiclo().block();

        assertThat(e.transferencias.obtener("TR-HUERFANA").estado()).isEqualTo(EstadoTransferencia.EXITOSA);
        assertThat(e.rii.enviadas).singleElement()
                .satisfies(orden -> assertThat(orden.referencia()).isEqualTo(huerfana.referenciaRii()));
    }

    @Test
    @DisplayName("Dos resoluciones concurrentes del mismo rechazo revierten una sola vez")
    void elReversoNoSeAplicaDosVeces() {
        Transferencia t = crearEnVerificacion();
        long saldoReservado = e.saldo("0012-3456-7804");

        e.resolutor.aplicar(t, new RespuestaRii.Rechazada("X")).block();
        e.resolutor.aplicar(t, new RespuestaRii.Rechazada("X")).block();

        assertThat(e.saldo("0012-3456-7804")).isEqualTo(saldoReservado + 1_004_000);
    }
}
