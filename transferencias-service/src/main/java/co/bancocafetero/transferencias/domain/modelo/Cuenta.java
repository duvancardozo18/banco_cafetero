package co.bancocafetero.transferencias.domain.modelo;

import co.bancocafetero.transferencias.domain.excepcion.CodigoRechazo;
import co.bancocafetero.transferencias.domain.excepcion.RechazoTransferenciaException;
import co.bancocafetero.transferencias.domain.servicio.CalculadoraGmf;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.MontoTransferencia;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import co.bancocafetero.transferencias.domain.valor.Pesos;

import java.time.YearMonth;
import java.util.Objects;

public record Cuenta(
        NumeroCuenta numero,
        Documento titular,
        TipoCuenta tipo,
        EstadoCuenta estado,
        Pesos saldoDisponible,
        boolean exentaGmf,
        Pesos acumuladoExentoMes,
        YearMonth mesAcumulado) {

    public Cuenta {
        Objects.requireNonNull(numero);
        Objects.requireNonNull(titular);
        Objects.requireNonNull(tipo);
        Objects.requireNonNull(estado);
        Objects.requireNonNull(saldoDisponible);
        Objects.requireNonNull(acumuladoExentoMes);
        Objects.requireNonNull(mesAcumulado);
    }

    public boolean perteneceA(Documento cliente) {
        return titular.equals(cliente);
    }

    public void verificarActiva() {
        if (estado != EstadoCuenta.ACTIVA) {
            throw new RechazoTransferenciaException(CodigoRechazo.CUENTA_NO_ACTIVA);
        }
    }

    public Pesos acumuladoExentoEn(YearMonth mes) {
        return mes.equals(mesAcumulado) ? acumuladoExentoMes : Pesos.CERO;
    }

    public Pesos cupoExentoRestante(YearMonth mes, ReglasTransferencia reglas) {
        if (!exentaGmf) {
            return Pesos.CERO;
        }
        return reglas.topeExentoMes().menosHastaCero(acumuladoExentoEn(mes));
    }

    public Debito prepararDebito(MontoTransferencia monto, Pesos transferidoHoy, YearMonth mes,
                                 ReglasTransferencia reglas) {
        verificarActiva();
        if (transferidoHoy.mas(monto.pesos()).esMayorQue(reglas.topeDiario())) {
            throw new RechazoTransferenciaException(CodigoRechazo.TOPE_DIARIO_EXCEDIDO);
        }
        Debito debito = CalculadoraGmf.calcular(monto, cupoExentoRestante(mes, reglas), reglas);
        if (debito.total().esMayorQue(saldoDisponible)) {
            throw new RechazoTransferenciaException(CodigoRechazo.SALDO_INSUFICIENTE);
        }
        return debito;
    }

    public Cuenta aplicarDebito(Debito debito, YearMonth mes) {
        Pesos acumulado = acumuladoExentoMes;
        YearMonth mesNuevo = mesAcumulado;
        if (exentaGmf) {
            acumulado = acumuladoExentoEn(mes).mas(debito.monto().pesos());
            mesNuevo = mes;
        }
        return new Cuenta(numero, titular, tipo, estado, saldoDisponible.menos(debito.total()),
                exentaGmf, acumulado, mesNuevo);
    }

    public Cuenta revertirDebito(Debito debito, YearMonth mesDelDebito) {
        Pesos acumulado = acumuladoExentoMes;
        if (exentaGmf && mesDelDebito.equals(mesAcumulado)) {
            acumulado = acumuladoExentoMes.menosHastaCero(debito.monto().pesos());
        }
        return new Cuenta(numero, titular, tipo, estado, saldoDisponible.mas(debito.total()),
                exentaGmf, acumulado, mesAcumulado);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Cuenta otra && numero.equals(otra.numero);
    }

    @Override
    public int hashCode() {
        return numero.hashCode();
    }
}
