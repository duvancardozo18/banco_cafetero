package co.bancocafetero.transferencias.domain.servicio;

import co.bancocafetero.transferencias.domain.modelo.ReglasTransferencia;
import co.bancocafetero.transferencias.domain.valor.MontoTransferencia;
import co.bancocafetero.transferencias.domain.valor.Pesos;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class CalculadoraGmfTest {

    private static final ReglasTransferencia REGLAS = ReglasTransferencia.vigentes2026();

    @ParameterizedTest(name = "monto {0}, cupo exento {1} -> GMF {2}")
    @CsvSource({
            "1000000,        0, 4000",
            "1000000,   430900, 2276",
            "1000000, 18330900,    0",
            "1125,           0,    5",
            "1124,           0,    4",
            "1000,           0,    4",
            "20000000,       0, 80000"
    })
    void calculaElGmfRedondeandoAlPesoMasCercano(long monto, long cupo, long gmfEsperado) {
        var debito = CalculadoraGmf.calcular(MontoTransferencia.reconstruir(monto), Pesos.de(cupo), REGLAS);
        assertThat(debito.gmf().valor()).isEqualTo(gmfEsperado);
        assertThat(debito.total().valor()).isEqualTo(monto + gmfEsperado);
    }
}
