package co.bancocafetero.transferencias.domain.servicio;

import co.bancocafetero.transferencias.domain.modelo.Debito;
import co.bancocafetero.transferencias.domain.modelo.ReglasTransferencia;
import co.bancocafetero.transferencias.domain.valor.MontoTransferencia;
import co.bancocafetero.transferencias.domain.valor.Pesos;

public final class CalculadoraGmf {

    private CalculadoraGmf() {
    }

    public static Debito calcular(MontoTransferencia monto, Pesos cupoExentoRestante, ReglasTransferencia reglas) {
        Pesos exenta = monto.pesos().minimo(cupoExentoRestante);
        Pesos gravable = monto.pesos().menos(exenta);
        long gmf = (Math.multiplyExact(gravable.valor(), reglas.tarifaGmfPorMil()) + 500) / 1000;
        return new Debito(monto, Pesos.de(gmf), exenta);
    }
}
