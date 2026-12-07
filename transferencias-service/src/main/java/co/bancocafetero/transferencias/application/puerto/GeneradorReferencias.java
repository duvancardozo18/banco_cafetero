package co.bancocafetero.transferencias.application.puerto;

import co.bancocafetero.transferencias.domain.valor.ReferenciaRii;
import reactor.core.publisher.Mono;

import java.time.LocalDate;

public interface GeneradorReferencias {

    Mono<ReferenciaRii> siguiente(LocalDate fechaColombia);
}
