package co.bancocafetero.transferencias.application.casouso;

import co.bancocafetero.transferencias.application.puerto.BeneficiarioRepositorio;
import co.bancocafetero.transferencias.application.puerto.RedInterbancaria;
import co.bancocafetero.transferencias.application.puerto.TransferenciaRepositorio;
import co.bancocafetero.transferencias.domain.modelo.OrdenRii;
import co.bancocafetero.transferencias.domain.modelo.RespuestaRii;
import co.bancocafetero.transferencias.domain.modelo.Transferencia;
import co.bancocafetero.transferencias.domain.servicio.PoliticaReconciliacion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

public class ReconciliarTransferenciasUseCase {

    private static final Logger log = LoggerFactory.getLogger(ReconciliarTransferenciasUseCase.class);
    static final String MOTIVO_NO_RECIBIDA = "NO_RECIBIDA_POR_RII";

    private final TransferenciaRepositorio transferencias;
    private final BeneficiarioRepositorio beneficiarios;
    private final RedInterbancaria rii;
    private final ResolutorTransferencia resolutor;
    private final PoliticaReconciliacion politica;
    private final Duration lease;
    private final int tamanoLote;
    private final int concurrencia;
    private final Clock clock;

    public ReconciliarTransferenciasUseCase(TransferenciaRepositorio transferencias,
                                            BeneficiarioRepositorio beneficiarios, RedInterbancaria rii,
                                            ResolutorTransferencia resolutor, PoliticaReconciliacion politica,
                                            Duration lease, int tamanoLote, int concurrencia, Clock clock) {
        this.transferencias = transferencias;
        this.beneficiarios = beneficiarios;
        this.rii = rii;
        this.resolutor = resolutor;
        this.politica = politica;
        this.lease = lease;
        this.tamanoLote = tamanoLote;
        this.concurrencia = concurrencia;
        this.clock = clock;
    }

    public Mono<Long> ejecutarCiclo() {
        Instant ahora = clock.instant();
        return transferencias.reclamarPendientes(ahora, ahora.plus(lease), tamanoLote)
                .flatMap(t -> reconciliar(t, ahora)
                        .onErrorResume(e -> {
                            log.error("reconciliacion fallida id={} ref={}: {}", t.id(), t.referenciaRii(),
                                    e.getClass().getSimpleName());
                            return Mono.just(t);
                        }), concurrencia)
                .filter(Transferencia::esFinal)
                .count();
    }

    Mono<Transferencia> reconciliar(Transferencia t, Instant ahora) {
        Mono<Transferencia> resultado = switch (politica.siguienteAccion(t, ahora)) {
            case REENVIAR -> reenviar(t, ahora);
            case CONSULTAR -> consultar(t, ahora);
        };
        return resultado.doOnNext(r -> {
            if (r.esFinal()) {
                log.info("reconciliacion ref={} -> {}", r.referenciaRii(), r.estado());
            } else if (politica.requiereAlerta(r, clock.instant())) {
                log.error("ALERTA transferencia sin estado final id={} ref={} estado={} creada={}",
                        r.id(), r.referenciaRii(), r.estado(), r.creada());
            }
        });
    }

    private Mono<Transferencia> reenviar(Transferencia t, Instant ahora) {
        Transferencia marcada = t.registrarReenvio(ahora);
        return transferencias.actualizarSiNoEsFinal(marcada)
                .flatMap(aplicado -> {
                    if (!aplicado) {
                        return transferencias.buscarPorId(t.id());
                    }
                    return beneficiarios.buscar(t.beneficiarioId())
                            .flatMap(b -> rii.enviar(OrdenRii.de(marcada, b)))
                            .flatMap(respuesta -> resolutor.aplicar(marcada, respuesta))
                            .switchIfEmpty(Mono.just(marcada));
                });
    }

    private Mono<Transferencia> consultar(Transferencia t, Instant ahora) {
        return rii.consultar(t.referenciaRii())
                .flatMap(respuesta -> {
                    if (respuesta instanceof RespuestaRii.NoRecibida) {
                        RespuestaRii interpretada = politica.noRecibidaEsDefinitiva(t, ahora)
                                ? new RespuestaRii.Rechazada(MOTIVO_NO_RECIBIDA)
                                : new RespuestaRii.SinRespuesta("404 dentro de la ventana de visibilidad");
                        return resolutor.aplicar(t, interpretada);
                    }
                    return resolutor.aplicar(t, respuesta);
                });
    }
}
