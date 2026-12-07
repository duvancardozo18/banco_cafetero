package co.bancocafetero.transferencias.domain.modelo;

import co.bancocafetero.transferencias.domain.valor.MontoTransferencia;
import co.bancocafetero.transferencias.domain.valor.Pesos;

public record Debito(MontoTransferencia monto, Pesos gmf, Pesos porcionExenta) {

    public Pesos total() {
        return monto.pesos().mas(gmf);
    }
}
