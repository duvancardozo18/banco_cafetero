package co.bancocafetero.transferencias.application.puerto;

import co.bancocafetero.transferencias.domain.modelo.Transferencia;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.IdempotencyKey;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;

public interface TransferenciaRepositorio {

    Mono<Transferencia> buscarPorId(String id);

    Mono<Transferencia> buscarPorIdempotencia(Documento cliente, IdempotencyKey key);

    Mono<Transferencia> insertar(Transferencia transferencia);

    Mono<Boolean> actualizarSiNoEsFinal(Transferencia transferencia);

    Flux<Transferencia> reclamarPendientes(Instant ahora, Instant hasta, int limite);
}
