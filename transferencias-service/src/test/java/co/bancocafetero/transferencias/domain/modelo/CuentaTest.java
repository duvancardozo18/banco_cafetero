package co.bancocafetero.transferencias.domain.modelo;

import co.bancocafetero.transferencias.domain.excepcion.CodigoRechazo;
import co.bancocafetero.transferencias.domain.excepcion.RechazoTransferenciaException;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.MontoTransferencia;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import co.bancocafetero.transferencias.domain.valor.Pesos;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CuentaTest {

    private static final ReglasTransferencia REGLAS = ReglasTransferencia.vigentes2026();
    private static final YearMonth NOV = YearMonth.of(2026, 11);

    private static Cuenta cuenta(long saldo, boolean exenta, long acumulado, EstadoCuenta estado) {
        return new Cuenta(NumeroCuenta.de("0012-3456-7801"), Documento.de("CC 1094887123"), TipoCuenta.AHORROS,
                estado, Pesos.de(saldo), exenta, Pesos.de(acumulado), NOV);
    }

    private static MontoTransferencia monto(long valor) {
        return MontoTransferencia.de(BigDecimal.valueOf(valor), REGLAS);
    }

    private static CodigoRechazo codigo(Runnable accion) {
        try {
            accion.run();
            throw new AssertionError("Se esperaba un rechazo");
        } catch (RechazoTransferenciaException e) {
            return e.codigo();
        }
    }

    @Test
    void cuentaExentaPagaGmfSoloSobreLoQueExcedeElCupo() {
        Debito d = cuenta(5_000_000, true, 17_900_000, EstadoCuenta.ACTIVA)
                .prepararDebito(monto(1_000_000), Pesos.de(1_800_000), NOV, REGLAS);

        assertThat(d.porcionExenta().valor()).isEqualTo(430_900);
        assertThat(d.gmf().valor()).isEqualTo(2_276);
        assertThat(d.total().valor()).isEqualTo(1_002_276);
    }

    @Test
    void elSaldoDebeCubrirMontoMasGmf() {
        Cuenta c = cuenta(1_003_000, false, 0, EstadoCuenta.ACTIVA);
        assertThat(codigo(() -> c.prepararDebito(monto(1_000_000), Pesos.CERO, NOV, REGLAS)))
                .isEqualTo(CodigoRechazo.SALDO_INSUFICIENTE);
    }

    @Test
    void elTopeSumaSoloMontosYPermiteLlegarExacto() {
        Cuenta c = cuenta(30_000_000, false, 0, EstadoCuenta.ACTIVA);

        assertThat(c.prepararDebito(monto(1_500_000), Pesos.de(18_500_000), NOV, REGLAS).total().valor())
                .isEqualTo(1_506_000);
        assertThat(codigo(() -> c.prepararDebito(monto(2_000_000), Pesos.de(18_500_000), NOV, REGLAS)))
                .isEqualTo(CodigoRechazo.TOPE_DIARIO_EXCEDIDO);
    }

    @Test
    void cuentaBloqueadaNoPuedeDebitar() {
        Cuenta c = cuenta(800_000, true, 0, EstadoCuenta.BLOQUEADA);
        assertThat(codigo(() -> c.prepararDebito(monto(10_000), Pesos.CERO, NOV, REGLAS)))
                .isEqualTo(CodigoRechazo.CUENTA_NO_ACTIVA);
    }

    @Test
    void aplicarYRevertirDejanLaCuentaComoEstaba() {
        Cuenta original = cuenta(5_000_000, true, 17_900_000, EstadoCuenta.ACTIVA);
        Debito d = original.prepararDebito(monto(1_000_000), Pesos.CERO, NOV, REGLAS);

        Cuenta debitada = original.aplicarDebito(d, NOV);
        assertThat(debitada.saldoDisponible().valor()).isEqualTo(3_997_724);
        assertThat(debitada.acumuladoExentoMes().valor()).isEqualTo(18_900_000);

        Cuenta revertida = debitada.revertirDebito(d, NOV);
        assertThat(revertida.saldoDisponible()).isEqualTo(original.saldoDisponible());
        assertThat(revertida.acumuladoExentoMes()).isEqualTo(original.acumuladoExentoMes());
    }

    @Test
    void enUnMesNuevoElAcumuladoExentoArrancaEnCero() {
        Cuenta c = cuenta(5_000_000, true, 17_900_000, EstadoCuenta.ACTIVA);
        YearMonth dic = YearMonth.of(2026, 12);

        assertThat(c.cupoExentoRestante(dic, REGLAS).valor()).isEqualTo(18_330_900);
        Debito d = c.prepararDebito(monto(1_000_000), Pesos.CERO, dic, REGLAS);
        assertThat(d.gmf()).isEqualTo(Pesos.CERO);
        assertThat(c.aplicarDebito(d, dic).mesAcumulado()).isEqualTo(dic);
    }

    @Test
    void laIgualdadEsPorNumeroDeCuenta() {
        assertThat(cuenta(1, false, 0, EstadoCuenta.ACTIVA)).isEqualTo(cuenta(2, true, 5, EstadoCuenta.BLOQUEADA));
    }

    @Test
    void reglasDe2026DanUnCupoExentoDe18330900() {
        assertThat(REGLAS.topeExentoMes().valor()).isEqualTo(18_330_900);
        assertThatThrownBy(() -> Pesos.de(-1)).isInstanceOf(IllegalArgumentException.class);
    }
}
