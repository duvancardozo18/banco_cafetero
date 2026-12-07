package co.bancocafetero.transferencias.application.casouso;

import co.bancocafetero.transferencias.application.puerto.TransferenciaRepositorio;
import co.bancocafetero.transferencias.domain.excepcion.RecursoNoEncontradoException;
import co.bancocafetero.transferencias.domain.modelo.Transferencia;
import co.bancocafetero.transferencias.domain.valor.Documento;
import reactor.core.publisher.Mono;

public class ConsultarTransferenciaUseCase {

    private final TransferenciaRepositorio transferencias;

    public ConsultarTransferenciaUseCase(TransferenciaRepositorio transferencias) {
        this.transferencias = transferencias;
    }

    public Mono<Transferencia> ejecutar(String id, Documento cliente) {
        return transferencias.buscarPorId(id)
                .filter(t -> t.documentoCliente().equals(cliente))
                .switchIfEmpty(Mono.error(() -> new RecursoNoEncontradoException("Transferencia")));
    }
}
