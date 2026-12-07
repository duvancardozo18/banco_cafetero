package co.bancocafetero.transferencias.infrastructure.log;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SaneadorDatosSensiblesTest {

    @Test
    @DisplayName("Línea DEBUG del incidente del 30 de octubre")
    void enmascaraLaLineaDebugDelIncidente() {
        String linea = "rii solicitud cuentaDestino=33300445566 documento=1088777666 monto=850000";

        assertThat(SaneadorDatosSensibles.sanear(linea))
                .isEqualTo("rii solicitud cuentaDestino=xxxx5566 documento=xxxx7666 monto=850000");
    }

    @Test
    void enmascaraCuentasDelBancoYDocumentosConTipo() {
        assertThat(SaneadorDatosSensibles.sanear("origen=0012-3456-7804 cliente=CC 1094887123 NIT 901234567"))
                .isEqualTo("origen=xxxx7804 cliente=CC xxxx7123 NIT xxxx4567");
    }

    @Test
    void noTocaReferenciasRiiNiUuidsNiMontos() {
        String linea = "ref=BCS20261130000000123 key=123e4567-e89b-12d3-a456-426614174000 saldo=250000000";
        assertThat(SaneadorDatosSensibles.sanear(linea)).isEqualTo(linea);
    }
}
