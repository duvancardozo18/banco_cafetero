package co.bancocafetero.transferencias.application.puerto;

import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import co.bancocafetero.transferencias.domain.valor.Pesos;
import reactor.core.publisher.Mono;

import java.time.LocalDate;

public interface AcumuladoDiarioRepositorio {

    Mono<Pesos> obtener(NumeroCuenta cuenta, LocalDate fechaColombia);

    Mono<Void> sumar(NumeroCuenta cuenta, LocalDate fechaColombia, long delta);
}
