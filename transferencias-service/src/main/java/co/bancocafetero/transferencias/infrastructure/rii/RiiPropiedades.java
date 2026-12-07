package co.bancocafetero.transferencias.infrastructure.rii;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "rii")
public record RiiPropiedades(
        String url,
        String apiKey,
        String apiKeyArchivo,
        Duration relecturaClave,
        Duration timeoutConexion,
        Duration timeoutEnvio,
        Duration timeoutConsulta,
        int maxConexiones,
        Duration esperaPorConexion,
        Circuito circuito) {

    public record Circuito(float porcentajeFallas, int ventana, Duration esperaAbierto) {
    }
}
