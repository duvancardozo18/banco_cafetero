package co.bancocafetero.transferencias.infrastructure.configuracion;

import co.bancocafetero.transferencias.domain.modelo.ReglasTransferencia;
import co.bancocafetero.transferencias.domain.valor.Pesos;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.ZoneId;

@ConfigurationProperties(prefix = "transferencias.reglas")
public record ReglasPropiedades(
        long montoMinimo,
        long montoMaximo,
        long topeDiario,
        long valorUvt,
        int uvtExentasMes,
        int tarifaGmfPorMil,
        String zonaHoraria) {

    public ReglasTransferencia aDominio() {
        return new ReglasTransferencia(Pesos.de(montoMinimo), Pesos.de(montoMaximo), Pesos.de(topeDiario),
                Pesos.de(valorUvt), uvtExentasMes, tarifaGmfPorMil, ZoneId.of(zonaHoraria));
    }
}
