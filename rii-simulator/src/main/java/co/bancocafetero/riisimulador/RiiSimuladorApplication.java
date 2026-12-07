package co.bancocafetero.riisimulador;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;

import java.time.Clock;

@SpringBootApplication
@ConfigurationPropertiesScan
public class RiiSimuladorApplication {

    public static void main(String[] args) {
        SpringApplication.run(RiiSimuladorApplication.class, args);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    RegistroOrdenes registroOrdenes(SimuladorPropiedades propiedades, Clock clock) {
        return new RegistroOrdenes(propiedades.retrasoVisibilidad(), propiedades.zona(), clock);
    }
}
