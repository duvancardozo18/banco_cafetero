package co.bancocafetero.riisimulador;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.time.ZoneId;

@ConfigurationProperties(prefix = "simulador")
public record SimuladorPropiedades(
        String apiKey,
        String modoLatencia,
        long p50Ms,
        long p99Ms,
        long maxMs,
        double probabilidadRechazo,
        double probabilidad503,
        double probabilidadColgar,
        Duration retrasoVisibilidad,
        ZoneId zona) {
}
