package co.bancocafetero.transferencias.domain.valor;

import co.bancocafetero.transferencias.domain.excepcion.CodigoRechazo;
import co.bancocafetero.transferencias.domain.excepcion.RechazoTransferenciaException;
import co.bancocafetero.transferencias.domain.modelo.ReglasTransferencia;

import java.math.BigDecimal;

public record MontoTransferencia(Pesos pesos) {

    public static MontoTransferencia de(BigDecimal valor, ReglasTransferencia reglas) {
        if (valor == null || valor.signum() <= 0 || valor.stripTrailingZeros().scale() > 0) {
            throw new RechazoTransferenciaException(CodigoRechazo.MONTO_INVALIDO);
        }
        if (valor.compareTo(BigDecimal.valueOf(reglas.montoMinimo().valor())) < 0
                || valor.compareTo(BigDecimal.valueOf(reglas.montoMaximo().valor())) > 0) {
            throw new RechazoTransferenciaException(CodigoRechazo.MONTO_INVALIDO);
        }
        return new MontoTransferencia(Pesos.de(valor.longValueExact()));
    }

    public static MontoTransferencia reconstruir(long valor) {
        return new MontoTransferencia(Pesos.de(valor));
    }

    public long valor() {
        return pesos.valor();
    }

    @Override
    public String toString() {
        return pesos.toString();
    }
}
