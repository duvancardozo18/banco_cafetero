package co.bancocafetero.transferencias.infrastructure.rii;

import co.bancocafetero.transferencias.application.puerto.RedInterbancaria;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.netty.channel.ChannelOption;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;
import reactor.netty.resources.ConnectionProvider;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.TimeoutException;

@Configuration
public class RiiConfig {

    @Bean
    public ProveedorClaveRii proveedorClaveRii(RiiPropiedades p, Clock clock) {
        return new ProveedorClaveRii(p.apiKey(), p.apiKeyArchivo(), p.relecturaClave(), clock);
    }

    @Bean
    public CircuitBreaker circuitoRii(RiiPropiedades p) {
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(p.circuito().ventana())
                .minimumNumberOfCalls(p.circuito().ventana())
                .failureRateThreshold(p.circuito().porcentajeFallas())
                .waitDurationInOpenState(p.circuito().esperaAbierto())
                .permittedNumberOfCallsInHalfOpenState(5)
                .recordExceptions(TimeoutException.class, RiiHttpAdaptador.RiiErrorHttpException.class,
                        org.springframework.web.reactive.function.client.WebClientRequestException.class)
                .build();
        return CircuitBreaker.of("rii", config);
    }

    @Bean
    public RedInterbancaria redInterbancaria(WebClient.Builder builder, RiiPropiedades p,
                                             ProveedorClaveRii clave, CircuitBreaker circuitoRii) {
        ConnectionProvider pool = ConnectionProvider.builder("rii")
                .maxConnections(p.maxConexiones())
                .pendingAcquireTimeout(p.esperaPorConexion())
                .maxIdleTime(Duration.ofSeconds(30))
                .build();
        HttpClient http = HttpClient.create(pool)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, (int) p.timeoutConexion().toMillis())
                .responseTimeout(p.timeoutEnvio());
        WebClient webClient = builder.clone()
                .baseUrl(p.url())
                .clientConnector(new ReactorClientHttpConnector(http))
                .build();
        return new RiiHttpAdaptador(webClient, clave, circuitoRii, p.timeoutEnvio(), p.timeoutConsulta());
    }
}
