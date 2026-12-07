package co.bancocafetero.riisimulador;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class RegistroOrdenesTest {

    private static final String REF = "BCS20261130000000123";
    private final AtomicReference<Instant> ahora = new AtomicReference<>(Instant.parse("2026-11-30T17:00:00Z"));
    private final Clock clock = new Clock() {
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return ahora.get(); }
    };
    private final RegistroOrdenes registro = new RegistroOrdenes(Duration.ofSeconds(30), ZoneId.of("America/Bogota"), clock);

    @Test
    void segundaOrdenConLaMismaReferenciaElMismoDiaEsDuplicadaYConservaElEstadoOriginal() {
        registro.registrar(REF, "ACEPTADA", null);
        RegistroOrdenes.ResultadoRegistro segundo = registro.registrar(REF, "RECHAZADA", "X");

        assertThat(segundo.duplicada()).isTrue();
        assertThat(segundo.orden().estado()).isEqualTo("ACEPTADA");
    }

    @Test
    void laConsultaResponde404DuranteLosPrimeros30Segundos() {
        registro.registrar(REF, "ACEPTADA", null);

        ahora.set(ahora.get().plusSeconds(29));
        assertThat(registro.consultar(REF)).isEmpty();

        ahora.set(ahora.get().plusSeconds(1));
        assertThat(registro.consultar(REF)).get().extracting(RegistroOrdenes.Orden::estado).isEqualTo("ACEPTADA");
    }

    @Test
    void alDiaSiguienteLaMismaReferenciaSeRegistraComoOrdenNueva() {
        registro.registrar(REF, "ACEPTADA", null);
        ahora.set(ahora.get().plus(Duration.ofDays(1)));

        assertThat(registro.registrar(REF, "ACEPTADA", null).duplicada()).isFalse();
    }
}
