package co.bancocafetero.transferencias.application.fakes;

import co.bancocafetero.transferencias.application.puerto.CuentaRepositorio;
import co.bancocafetero.transferencias.domain.modelo.Cuenta;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class CuentasEnMemoria implements CuentaRepositorio, ConInstantanea {

    private final Map<NumeroCuenta, Cuenta> cuentas = new ConcurrentHashMap<>();

    public void agregar(Cuenta cuenta) {
        cuentas.put(cuenta.numero(), cuenta);
    }

    public Cuenta obtener(String numero) {
        return cuentas.get(NumeroCuenta.de(numero));
    }

    @Override
    public Mono<Cuenta> buscar(NumeroCuenta numero) {
        return Mono.justOrEmpty(cuentas.get(numero));
    }

    @Override
    public Mono<Cuenta> buscarParaActualizar(NumeroCuenta numero) {
        return buscar(numero);
    }

    @Override
    public Mono<Void> guardar(Cuenta cuenta) {
        return Mono.fromRunnable(() -> cuentas.put(cuenta.numero(), cuenta));
    }

    @Override
    public Object instantanea() {
        return new HashMap<>(cuentas);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void restaurar(Object instantanea) {
        cuentas.clear();
        cuentas.putAll((Map<NumeroCuenta, Cuenta>) instantanea);
    }
}
