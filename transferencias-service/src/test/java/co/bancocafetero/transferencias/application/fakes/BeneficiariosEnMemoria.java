package co.bancocafetero.transferencias.application.fakes;

import co.bancocafetero.transferencias.application.puerto.BeneficiarioRepositorio;
import co.bancocafetero.transferencias.domain.modelo.Beneficiario;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class BeneficiariosEnMemoria implements BeneficiarioRepositorio {

    private final Map<String, Beneficiario> beneficiarios = new ConcurrentHashMap<>();

    public void agregar(Beneficiario beneficiario) {
        beneficiarios.put(beneficiario.id(), beneficiario);
    }

    @Override
    public Mono<Beneficiario> buscar(String id) {
        return Mono.justOrEmpty(beneficiarios.get(id));
    }
}
