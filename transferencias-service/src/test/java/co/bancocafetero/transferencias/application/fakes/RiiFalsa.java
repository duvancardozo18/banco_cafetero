package co.bancocafetero.transferencias.application.fakes;

import co.bancocafetero.transferencias.application.puerto.RedInterbancaria;
import co.bancocafetero.transferencias.domain.modelo.OrdenRii;
import co.bancocafetero.transferencias.domain.modelo.RespuestaRii;
import co.bancocafetero.transferencias.domain.valor.ReferenciaRii;
import reactor.core.publisher.Mono;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class RiiFalsa implements RedInterbancaria {

    public final List<OrdenRii> enviadas = new CopyOnWriteArrayList<>();
    public final List<ReferenciaRii> consultadas = new CopyOnWriteArrayList<>();
    private final Deque<RespuestaRii> respuestasEnvio = new ArrayDeque<>();
    private final Deque<RespuestaRii> respuestasConsulta = new ArrayDeque<>();
    public RespuestaRii respuestaFijaEnvio;
    public RespuestaRii respuestaFijaConsulta;
    public boolean disponible = true;

    public synchronized RiiFalsa responderEnvio(RespuestaRii... respuestas) {
        respuestasEnvio.addAll(List.of(respuestas));
        return this;
    }

    public synchronized RiiFalsa responderConsulta(RespuestaRii... respuestas) {
        respuestasConsulta.addAll(List.of(respuestas));
        return this;
    }

    @Override
    public synchronized Mono<RespuestaRii> enviar(OrdenRii orden) {
        enviadas.add(orden);
        if (!respuestasEnvio.isEmpty()) {
            return Mono.just(respuestasEnvio.poll());
        }
        return Mono.just(respuestaFijaEnvio != null ? respuestaFijaEnvio : new RespuestaRii.Aceptada());
    }

    @Override
    public synchronized Mono<RespuestaRii> consultar(ReferenciaRii referencia) {
        consultadas.add(referencia);
        if (!respuestasConsulta.isEmpty()) {
            return Mono.just(respuestasConsulta.poll());
        }
        return Mono.just(respuestaFijaConsulta != null ? respuestaFijaConsulta : new RespuestaRii.NoRecibida());
    }

    @Override
    public boolean disponible() {
        return disponible;
    }
}
