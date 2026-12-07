package co.bancocafetero.transferencias.application.puerto;

import co.bancocafetero.transferencias.domain.modelo.OrdenRii;
import co.bancocafetero.transferencias.domain.modelo.RespuestaRii;
import co.bancocafetero.transferencias.domain.valor.ReferenciaRii;
import reactor.core.publisher.Mono;

public interface RedInterbancaria {

    Mono<RespuestaRii> enviar(OrdenRii orden);

    Mono<RespuestaRii> consultar(ReferenciaRii referencia);

    boolean disponible();
}
