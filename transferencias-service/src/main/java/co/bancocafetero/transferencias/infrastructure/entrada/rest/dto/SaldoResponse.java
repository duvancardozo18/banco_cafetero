package co.bancocafetero.transferencias.infrastructure.entrada.rest.dto;

import co.bancocafetero.transferencias.application.dto.SaldoCuenta;

public record SaldoResponse(
        long saldoDisponible,
        long cupoExentoRestanteMes,
        long montoTransferidoHoy,
        long topeRestanteHoy) {

    public static SaldoResponse de(SaldoCuenta s) {
        return new SaldoResponse(s.saldoDisponible().valor(), s.cupoExentoRestanteMes().valor(),
                s.montoTransferidoHoy().valor(), s.topeRestanteHoy().valor());
    }
}
