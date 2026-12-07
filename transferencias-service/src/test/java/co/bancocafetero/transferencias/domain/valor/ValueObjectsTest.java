package co.bancocafetero.transferencias.domain.valor;

import co.bancocafetero.transferencias.domain.excepcion.CodigoRechazo;
import co.bancocafetero.transferencias.domain.excepcion.RechazoTransferenciaException;
import co.bancocafetero.transferencias.domain.excepcion.SolicitudInvalidaException;
import co.bancocafetero.transferencias.domain.modelo.ReglasTransferencia;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ValueObjectsTest {

    private static final ReglasTransferencia REGLAS = ReglasTransferencia.vigentes2026();

    @ParameterizedTest
    @ValueSource(strings = {"1000", "20000000", "1000.00", "5000000"})
    void montosValidos(String valor) {
        assertThat(MontoTransferencia.de(new BigDecimal(valor), REGLAS).valor())
                .isEqualTo(new BigDecimal(valor).longValueExact());
    }

    @ParameterizedTest
    @ValueSource(strings = {"999", "20000001", "0", "-1", "1000.5", "1500.001"})
    void montosInvalidos(String valor) {
        assertThatThrownBy(() -> MontoTransferencia.de(new BigDecimal(valor), REGLAS))
                .isInstanceOfSatisfying(RechazoTransferenciaException.class,
                        e -> assertThat(e.codigo()).isEqualTo(CodigoRechazo.MONTO_INVALIDO));
    }

    @Test
    void montoNuloEsInvalido() {
        assertThatThrownBy(() -> MontoTransferencia.de(null, REGLAS)).isInstanceOf(RechazoTransferenciaException.class);
    }

    @Test
    void toStringDeLosValueObjectsSoloMuestraLosUltimos4Digitos() {
        assertThat(NumeroCuenta.de("0012-3456-7801").toString()).isEqualTo("xxxx7801");
        assertThat(Documento.de("CC 1094887123").toString()).isEqualTo("CC xxxx7123");
        assertThat(Documento.de("NIT 901234567").toString()).isEqualTo("NIT xxxx4567");
        assertThat(new CuentaExterna("1013", "33300445566").toString()).isEqualTo("1013/xxxx5566");
        assertThat(Documento.de("CC 1094887123").valor()).isEqualTo("CC 1094887123");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "1094887123", "XX 123456", "CC 12"})
    void documentoConFormatoInvalido(String texto) {
        assertThatThrownBy(() -> Documento.de(texto)).isInstanceOf(SolicitudInvalidaException.class);
    }

    @Test
    void numeroDeCuentaConFormatoInvalido() {
        assertThatThrownBy(() -> NumeroCuenta.de("001234567801")).isInstanceOf(SolicitudInvalidaException.class);
    }

    @Test
    void idempotencyKeyDebeSerUuid() {
        assertThatThrownBy(() -> IdempotencyKey.de("no-es-uuid")).isInstanceOf(SolicitudInvalidaException.class);
        assertThat(IdempotencyKey.de("123e4567-e89b-12d3-a456-426614174000")).isNotNull();
    }

    @Test
    void referenciaRiiTiene20CaracteresYLlevaLaFecha() {
        ReferenciaRii r = ReferenciaRii.generar(LocalDate.of(2026, 11, 30), 191_877);

        assertThat(r.valor()).isEqualTo("BCS20261130000191877").hasSize(20);
        assertThat(r.fecha()).isEqualTo(LocalDate.of(2026, 11, 30));
    }
}
