package co.bancocafetero.transferencias.application.fakes;

import co.bancocafetero.transferencias.application.puerto.AcumuladoDiarioRepositorio;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import co.bancocafetero.transferencias.domain.valor.Pesos;
import reactor.core.publisher.Mono;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class AcumuladosEnMemoria implements AcumuladoDiarioRepositorio, ConInstantanea {

    private final Map<String, Long> montos = new ConcurrentHashMap<>();

    public long obtener(String cuenta, LocalDate fecha) {
        return montos.getOrDefault(clave(NumeroCuenta.de(cuenta), fecha), 0L);
    }

    @Override
    public Mono<Pesos> obtener(NumeroCuenta cuenta, LocalDate fechaColombia) {
        return Mono.fromSupplier(() -> Pesos.de(montos.getOrDefault(clave(cuenta, fechaColombia), 0L)));
    }

    @Override
    public Mono<Void> sumar(NumeroCuenta cuenta, LocalDate fechaColombia, long delta) {
        return Mono.fromRunnable(() -> montos.merge(clave(cuenta, fechaColombia), delta, Long::sum));
    }

    @Override
    public Object instantanea() {
        return new HashMap<>(montos);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void restaurar(Object instantanea) {
        montos.clear();
        montos.putAll((Map<String, Long>) instantanea);
    }

    private static String clave(NumeroCuenta cuenta, LocalDate fecha) {
        return cuenta.valor() + "|" + fecha;
    }
}
