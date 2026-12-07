package co.bancocafetero.transferencias.domain.modelo;

import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.IdempotencyKey;
import co.bancocafetero.transferencias.domain.valor.MontoTransferencia;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import co.bancocafetero.transferencias.domain.valor.Pesos;
import co.bancocafetero.transferencias.domain.valor.ReferenciaRii;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransferenciaTest {

    private static final Instant AHORA = Instant.parse("2026-11-30T18:00:00Z");

    private static Transferencia nueva() {
        return Transferencia.nueva("T", new IdempotencyKey(UUID.randomUUID()), "h", Documento.de("CC 1094887123"),
                NumeroCuenta.de("0012-3456-7801"), "B-01",
                new Debito(MontoTransferencia.reconstruir(1_000_000), Pesos.de(4_000), Pesos.CERO), null,
                ReferenciaRii.generar(LocalDate.of(2026, 11, 30), 1), AHORA);
    }

    @Test
    void nuevaQuedaEnProcesoConGraciaDe30SegundosParaElReconciliador() {
        Transferencia t = nueva();
        assertThat(t.estado()).isEqualTo(EstadoTransferencia.EN_PROCESO);
        assertThat(t.proximaVerificacion()).isEqualTo(AHORA.plusSeconds(30));
        assertThat(t.totalDebitado().valor()).isEqualTo(1_004_000);
    }

    @Test
    void transicionesValidas() {
        Transferencia enVerificacion = nueva().marcarEnVerificacion(AHORA, Duration.ofSeconds(5));
        assertThat(enVerificacion.estado()).isEqualTo(EstadoTransferencia.EN_VERIFICACION);
        assertThat(enVerificacion.proximaVerificacion()).isEqualTo(AHORA.plusSeconds(5));

        Transferencia exitosa = enVerificacion.confirmar(AHORA);
        assertThat(exitosa.estado()).isEqualTo(EstadoTransferencia.EXITOSA);
        assertThat(exitosa.proximaVerificacion()).isNull();
    }

    @Test
    void unEstadoFinalNoCambia() {
        Transferencia exitosa = nueva().confirmar(AHORA);
        assertThatThrownBy(() -> exitosa.rechazar("X", AHORA)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> exitosa.marcarEnVerificacion(AHORA, Duration.ZERO))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void registrarReenvioCuentaElIntentoYActualizaElUltimoEnvio() {
        Instant luego = AHORA.plusSeconds(10);
        Transferencia t = nueva().registrarReenvio(luego);
        assertThat(t.intentosRii()).isEqualTo(2);
        assertThat(t.ultimoEnvioRii()).isEqualTo(luego);
    }
}
