package co.bancocafetero.transferencias.application.casouso;

import co.bancocafetero.transferencias.application.dto.SaldoCuenta;
import co.bancocafetero.transferencias.application.fakes.Escenario;
import co.bancocafetero.transferencias.domain.excepcion.AccesoDenegadoException;
import co.bancocafetero.transferencias.domain.excepcion.RecursoNoEncontradoException;
import co.bancocafetero.transferencias.domain.modelo.EstadoTransferencia;
import co.bancocafetero.transferencias.domain.modelo.Transferencia;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class ConsultasUseCaseTest {

    private final Escenario e = new Escenario();

    private SaldoCuenta saldo(String cuenta, String cliente) {
        return e.consultarSaldo.ejecutar(NumeroCuenta.de(cuenta), Documento.de(cliente)).block();
    }

    @Test
    void saldoDe7803MuestraElTopeConsumidoSoloConTransferenciasDelDiaColombiaNoRechazadas() {
        SaldoCuenta s = saldo("0012-3456-7803", "CC 1094901222");

        assertThat(s.saldoDisponible().valor()).isEqualTo(30_000_000);
        assertThat(s.montoTransferidoHoy().valor()).isEqualTo(18_500_000);
        assertThat(s.topeRestanteHoy().valor()).isEqualTo(1_500_000);
        assertThat(s.cupoExentoRestanteMes().valor()).isZero();
    }

    @Test
    void saldoDe7801MuestraElCupoExentoRestante() {
        SaldoCuenta s = saldo("0012-3456-7801", "CC 1094887123");

        assertThat(s.cupoExentoRestanteMes().valor()).isEqualTo(430_900);
        assertThat(s.montoTransferidoHoy().valor()).isEqualTo(1_800_000);
        assertThat(s.topeRestanteHoy().valor()).isEqualTo(18_200_000);
    }

    @Test
    void elCupoExentoSeReiniciaAlCambiarDeMes() {
        e.reloj.fijar(Instant.parse("2026-12-01T15:00:00Z"));

        SaldoCuenta s = saldo("0012-3456-7801", "CC 1094887123");

        assertThat(s.cupoExentoRestanteMes().valor()).isEqualTo(18_330_900);
        assertThat(s.montoTransferidoHoy().valor()).isZero();
        assertThat(s.topeRestanteHoy().valor()).isEqualTo(20_000_000);
    }

    @Test
    void saldoDeCuentaAjenaEsAccesoDenegado() {
        StepVerifier.create(e.consultarSaldo.ejecutar(NumeroCuenta.de("0012-3456-7803"), Documento.de("CC 41923554")))
                .expectError(AccesoDenegadoException.class)
                .verify();
    }

    @Test
    void consultarTransferenciaPropia() {
        Transferencia t = e.consultarTransferencia.ejecutar("T-03", Documento.de("CC 1094901222")).block();

        assertThat(t.estado()).isEqualTo(EstadoTransferencia.EN_VERIFICACION);
        assertThat(t.totalDebitado().valor()).isEqualTo(5_020_000);
    }

    @Test
    void transferenciaDeOtroClienteRespondeComoInexistente() {
        StepVerifier.create(e.consultarTransferencia.ejecutar("T-03", Documento.de("CC 41923554")))
                .expectError(RecursoNoEncontradoException.class)
                .verify();
        StepVerifier.create(e.consultarTransferencia.ejecutar("T-99", Documento.de("CC 1094901222")))
                .expectError(RecursoNoEncontradoException.class)
                .verify();
    }
}
