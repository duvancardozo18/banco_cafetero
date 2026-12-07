package co.bancocafetero.transferencias.application.fakes;

import co.bancocafetero.transferencias.application.puerto.Transacciones;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class TransaccionesEnMemoria implements Transacciones {

    private final List<ConInstantanea> repositorios;
    public int ejecutadas;
    public int revertidas;

    public TransaccionesEnMemoria(ConInstantanea... repositorios) {
        this.repositorios = List.of(repositorios);
    }

    @Override
    public synchronized <T> Mono<T> ejecutar(Supplier<Mono<T>> trabajo) {
        return Mono.defer(() -> {
            ejecutadas++;
            List<Object> antes = new ArrayList<>();
            repositorios.forEach(r -> antes.add(r.instantanea()));
            return trabajo.get().doOnError(e -> {
                revertidas++;
                for (int i = 0; i < repositorios.size(); i++) {
                    repositorios.get(i).restaurar(antes.get(i));
                }
            });
        });
    }
}
