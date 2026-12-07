package co.bancocafetero.transferencias.application.puerto;

import co.bancocafetero.transferencias.domain.modelo.Beneficiario;
import reactor.core.publisher.Mono;

public interface BeneficiarioRepositorio {

    Mono<Beneficiario> buscar(String id);
}
