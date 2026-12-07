package co.bancocafetero.transferencias.domain.modelo;

import co.bancocafetero.transferencias.domain.valor.Pesos;

import java.time.ZoneId;
import java.util.Objects;

public record ReglasTransferencia(
        Pesos montoMinimo,
        Pesos montoMaximo,
        Pesos topeDiario,
        Pesos valorUvt,
        int uvtExentasMes,
        int tarifaGmfPorMil,
        ZoneId zonaHoraria) {

    public ReglasTransferencia {
        Objects.requireNonNull(montoMinimo);
        Objects.requireNonNull(montoMaximo);
        Objects.requireNonNull(topeDiario);
        Objects.requireNonNull(valorUvt);
        Objects.requireNonNull(zonaHoraria);
    }

    public static ReglasTransferencia vigentes2026() {
        return new ReglasTransferencia(Pesos.de(1_000), Pesos.de(20_000_000), Pesos.de(20_000_000),
                Pesos.de(52_374), 350, 4, ZoneId.of("America/Bogota"));
    }

    public Pesos topeExentoMes() {
        return Pesos.de(Math.multiplyExact(valorUvt.valor(), uvtExentasMes));
    }
}
