package co.bancocafetero.transferencias.infrastructure.programacion;

import co.bancocafetero.transferencias.application.casouso.ReconciliarTransferenciasUseCase;
import co.bancocafetero.transferencias.infrastructure.configuracion.ReconciliacionPropiedades;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Component
@ConditionalOnProperty(name = "transferencias.reconciliacion.habilitada", havingValue = "true", matchIfMissing = true)
public class ReconciliadorProgramado {

    private static final Logger log = LoggerFactory.getLogger(ReconciliadorProgramado.class);

    private final ReconciliarTransferenciasUseCase casoDeUso;
    private final ReconciliacionPropiedades propiedades;
    private Disposable suscripcion;

    public ReconciliadorProgramado(ReconciliarTransferenciasUseCase casoDeUso, ReconciliacionPropiedades propiedades) {
        this.casoDeUso = casoDeUso;
        this.propiedades = propiedades;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void iniciar() {
        suscripcion = Flux.interval(propiedades.intervalo())
                .onBackpressureDrop()
                .concatMap(tick -> casoDeUso.ejecutarCiclo()
                        .onErrorResume(e -> {
                            log.error("ciclo de reconciliacion fallido: {}", e.getClass().getSimpleName());
                            return Mono.just(0L);
                        }))
                .subscribe(resueltas -> {
                    if (resueltas > 0) {
                        log.info("reconciliacion: {} transferencias llevadas a estado final", resueltas);
                    }
                });
    }

    @PreDestroy
    public void detener() {
        if (suscripcion != null) {
            suscripcion.dispose();
        }
    }
}
