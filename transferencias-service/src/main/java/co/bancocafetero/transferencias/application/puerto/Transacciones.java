package co.bancocafetero.transferencias.application.puerto;

import reactor.core.publisher.Mono;

import java.util.function.Supplier;

public interface Transacciones {

    <T> Mono<T> ejecutar(Supplier<Mono<T>> trabajo);
}
