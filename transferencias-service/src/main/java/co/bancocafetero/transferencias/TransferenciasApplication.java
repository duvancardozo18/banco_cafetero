package co.bancocafetero.transferencias;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class TransferenciasApplication {

    public static void main(String[] args) {
        SpringApplication.run(TransferenciasApplication.class, args);
    }
}
