package co.bancocafetero.transferencias.domain.servicio;

import co.bancocafetero.transferencias.domain.modelo.Debito;
import co.bancocafetero.transferencias.domain.modelo.Transferencia;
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
import java.time.ZoneId;
import java.util.UUID;

import static co.bancocafetero.transferencias.domain.servicio.PoliticaReconciliacion.Accion.CONSULTAR;
import static co.bancocafetero.transferencias.domain.servicio.PoliticaReconciliacion.Accion.REENVIAR;
import static org.assertj.core.api.Assertions.assertThat;

class PoliticaReconciliacionTest {

    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    private final PoliticaReconciliacion politica = PoliticaReconciliacion.porDefecto(BOGOTA);

    private static Transferencia creadaEn(Instant creada) {
        return Transferencia.nueva("T", new IdempotencyKey(UUID.randomUUID()), "h", Documento.de("CC 1094887123"),
                NumeroCuenta.de("0012-3456-7801"), "B-01",
                new Debito(MontoTransferencia.reconstruir(1_000), Pesos.de(4), Pesos.CERO), null,
                ReferenciaRii.generar(LocalDate.ofInstant(creada, BOGOTA), 1), creada);
    }

    @Test
    void reenviaElMismoDiaDentroDeLaVentanaYLuegoSoloConsulta() {
        Instant t0 = Instant.parse("2026-11-30T18:00:00Z");
        Transferencia t = creadaEn(t0);

        assertThat(politica.siguienteAccion(t, t0.plusSeconds(10))).isEqualTo(REENVIAR);
        assertThat(politica.siguienteAccion(t, t0.plus(Duration.ofSeconds(179)))).isEqualTo(REENVIAR);
        assertThat(politica.siguienteAccion(t, t0.plus(Duration.ofMinutes(3)))).isEqualTo(CONSULTAR);
    }

    @Test
    void despuesDeMedianocheColombiaSoloConsulta() {
        Instant t0 = Instant.parse("2026-12-01T04:59:50Z");
        Transferencia t = creadaEn(t0);

        assertThat(politica.siguienteAccion(t, t0.plusSeconds(5))).isEqualTo(REENVIAR);
        assertThat(politica.siguienteAccion(t, t0.plusSeconds(15))).isEqualTo(CONSULTAR);
    }

    @Test
    void un404EsDefinitivoSolo60SegundosDespuesDelUltimoEnvio() {
        Instant t0 = Instant.parse("2026-11-30T18:00:00Z");
        Transferencia t = creadaEn(t0);

        assertThat(politica.noRecibidaEsDefinitiva(t, t0.plusSeconds(59))).isFalse();
        assertThat(politica.noRecibidaEsDefinitiva(t, t0.plusSeconds(60))).isTrue();
    }

    @Test
    void alertaACuatroMinutosSiNoEsFinal() {
        Instant t0 = Instant.parse("2026-11-30T18:00:00Z");
        Transferencia t = creadaEn(t0);

        assertThat(politica.requiereAlerta(t, t0.plus(Duration.ofMinutes(4)).minusSeconds(1))).isFalse();
        assertThat(politica.requiereAlerta(t, t0.plus(Duration.ofMinutes(4)))).isTrue();
        assertThat(politica.requiereAlerta(t.confirmar(t0), t0.plus(Duration.ofMinutes(10)))).isFalse();
    }
}
