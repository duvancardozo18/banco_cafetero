package co.bancocafetero.transferencias.application.fakes;

import co.bancocafetero.transferencias.application.puerto.IdempotenciaDuplicadaException;
import co.bancocafetero.transferencias.application.puerto.TransferenciaRepositorio;
import co.bancocafetero.transferencias.domain.modelo.Transferencia;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.IdempotencyKey;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public class TransferenciasEnMemoria implements TransferenciaRepositorio, ConInstantanea {

    private final Map<String, Transferencia> transferencias = new LinkedHashMap<>();
    public boolean ocultarProximaBusquedaPorIdempotencia;

    public synchronized void agregar(Transferencia t) {
        transferencias.put(t.id(), t);
    }

    public synchronized Transferencia obtener(String id) {
        return transferencias.get(id);
    }

    public synchronized List<Transferencia> todas() {
        return List.copyOf(transferencias.values());
    }

    @Override
    public synchronized Mono<Transferencia> buscarPorId(String id) {
        return Mono.justOrEmpty(transferencias.get(id));
    }

    @Override
    public synchronized Mono<Transferencia> buscarPorIdempotencia(Documento cliente, IdempotencyKey key) {
        if (ocultarProximaBusquedaPorIdempotencia) {
            ocultarProximaBusquedaPorIdempotencia = false;
            return Mono.empty();
        }
        return Mono.justOrEmpty(porIdempotencia(cliente, key));
    }

    @Override
    public synchronized Mono<Transferencia> insertar(Transferencia t) {
        if (t.idempotencyKey() != null && porIdempotencia(t.documentoCliente(), t.idempotencyKey()).isPresent()) {
            return Mono.error(new IdempotenciaDuplicadaException());
        }
        transferencias.put(t.id(), t);
        return Mono.just(t);
    }

    @Override
    public synchronized Mono<Boolean> actualizarSiNoEsFinal(Transferencia t) {
        Transferencia actual = transferencias.get(t.id());
        if (actual == null || actual.esFinal()) {
            return Mono.just(false);
        }
        transferencias.put(t.id(), t);
        return Mono.just(true);
    }

    @Override
    public synchronized Flux<Transferencia> reclamarPendientes(Instant ahora, Instant hasta, int limite) {
        List<Transferencia> reclamadas = transferencias.values().stream()
                .filter(t -> !t.esFinal() && t.proximaVerificacion() != null && !t.proximaVerificacion().isAfter(ahora))
                .sorted(Comparator.comparing(Transferencia::proximaVerificacion))
                .limit(limite)
                .map(t -> conProximaVerificacion(t, hasta))
                .toList();
        reclamadas.forEach(t -> transferencias.put(t.id(), t));
        return Flux.fromIterable(reclamadas);
    }

    @Override
    public synchronized Object instantanea() {
        return new LinkedHashMap<>(transferencias);
    }

    @Override
    @SuppressWarnings("unchecked")
    public synchronized void restaurar(Object instantanea) {
        transferencias.clear();
        transferencias.putAll((Map<String, Transferencia>) instantanea);
    }

    private Optional<Transferencia> porIdempotencia(Documento cliente, IdempotencyKey key) {
        return transferencias.values().stream()
                .filter(t -> t.documentoCliente().equals(cliente) && Objects.equals(t.idempotencyKey(), key))
                .findFirst();
    }

    public static Transferencia conProximaVerificacion(Transferencia t, Instant proxima) {
        return new Transferencia(t.id(), t.idempotencyKey(), t.huellaSolicitud(), t.documentoCliente(),
                t.cuentaOrigen(), t.beneficiarioId(), t.monto(), t.gmf(), t.descripcion(), t.estado(),
                t.referenciaRii(), t.motivoRechazo(), t.creada(), t.actualizada(), t.intentosRii(),
                t.ultimoEnvioRii(), proxima);
    }
}
