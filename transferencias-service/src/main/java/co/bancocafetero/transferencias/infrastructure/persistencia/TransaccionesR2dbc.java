package co.bancocafetero.transferencias.infrastructure.persistencia;

import co.bancocafetero.transferencias.application.puerto.Transacciones;
import org.springframework.stereotype.Component;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

import java.util.function.Supplier;

@Component
public class TransaccionesR2dbc implements Transacciones {

    private final TransactionalOperator operador;

    public TransaccionesR2dbc(TransactionalOperator operador) {
        this.operador = operador;
    }

    @Override
    public <T> Mono<T> ejecutar(Supplier<Mono<T>> trabajo) {
        return operador.transactional(Mono.defer(trabajo));
    }
}
