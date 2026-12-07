package co.bancocafetero.transferencias.application.dto;

import co.bancocafetero.transferencias.domain.modelo.Cuenta;
import co.bancocafetero.transferencias.domain.modelo.ReglasTransferencia;
import co.bancocafetero.transferencias.domain.valor.Pesos;

import java.time.YearMonth;

public record SaldoCuenta(
        Pesos saldoDisponible,
        Pesos cupoExentoRestanteMes,
        Pesos montoTransferidoHoy,
        Pesos topeRestanteHoy) {

    public static SaldoCuenta de(Cuenta cuenta, Pesos transferidoHoy, YearMonth mes, ReglasTransferencia reglas) {
        return new SaldoCuenta(
                cuenta.saldoDisponible(),
                cuenta.cupoExentoRestante(mes, reglas),
                transferidoHoy,
                reglas.topeDiario().menosHastaCero(transferidoHoy));
    }
}
