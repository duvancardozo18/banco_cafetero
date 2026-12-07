package co.bancocafetero.transferencias.infrastructure.configuracion;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "transferencias.reconciliacion")
public record ReconciliacionPropiedades(
        boolean habilitada,
        Duration intervalo,
        Duration lease,
        int tamanoLote,
        int concurrencia,
        Duration esperaVerificacion,
        Duration ventanaReenvio,
        Duration esperaVisibilidad,
        Duration umbralAlerta) {
}
