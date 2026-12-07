package co.bancocafetero.transferencias.application.puerto;

import co.bancocafetero.transferencias.domain.modelo.Cuenta;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import reactor.core.publisher.Mono;

public interface CuentaRepositorio {

    Mono<Cuenta> buscar(NumeroCuenta numero);

    Mono<Cuenta> buscarParaActualizar(NumeroCuenta numero);

    Mono<Void> guardar(Cuenta cuenta);
}
