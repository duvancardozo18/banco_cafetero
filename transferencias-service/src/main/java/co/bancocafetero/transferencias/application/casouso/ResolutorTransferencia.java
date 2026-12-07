package co.bancocafetero.transferencias.application.casouso;

import co.bancocafetero.transferencias.application.puerto.AcumuladoDiarioRepositorio;
import co.bancocafetero.transferencias.application.puerto.CuentaRepositorio;
import co.bancocafetero.transferencias.application.puerto.TransferenciaRepositorio;
import co.bancocafetero.transferencias.application.puerto.Transacciones;
import co.bancocafetero.transferencias.domain.modelo.ReglasTransferencia;
import co.bancocafetero.transferencias.domain.modelo.RespuestaRii;
import co.bancocafetero.transferencias.domain.modelo.Transferencia;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

public class ResolutorTransferencia {

    private static final Logger log = LoggerFactory.getLogger(ResolutorTransferencia.class);

    private final TransferenciaRepositorio transferencias;
    private final CuentaRepositorio cuentas;
    private final AcumuladoDiarioRepositorio acumulados;
    private final Transacciones transacciones;
    private final ReglasTransferencia reglas;
    private final Duration esperaVerificacion;
    private final Clock clock;

    public ResolutorTransferencia(TransferenciaRepositorio transferencias, CuentaRepositorio cuentas,
                                  AcumuladoDiarioRepositorio acumulados, Transacciones transacciones,
                                  ReglasTransferencia reglas, Duration esperaVerificacion, Clock clock) {
        this.transferencias = transferencias;
        this.cuentas = cuentas;
        this.acumulados = acumulados;
        this.transacciones = transacciones;
        this.reglas = reglas;
        this.esperaVerificacion = esperaVerificacion;
        this.clock = clock;
    }

    public Mono<Transferencia> aplicar(Transferencia t, RespuestaRii respuesta) {
        if (t.esFinal()) {
            return Mono.just(t);
        }
        Instant ahora = clock.instant();
        return switch (respuesta) {
            case RespuestaRii.Aceptada a -> guardar(t.confirmar(ahora));
            case RespuestaRii.Rechazada r -> rechazarConReverso(t, r.motivo(), ahora);
            case RespuestaRii.SinRespuesta s -> {
                log.warn("rii sin respuesta definitiva causa={} ref={} origen={} -> EN_VERIFICACION",
                        s.causa(), t.referenciaRii(), t.cuentaOrigen());
                yield guardar(t.marcarEnVerificacion(ahora, esperaVerificacion));
            }
            case RespuestaRii.NoRecibida n -> guardar(t.marcarEnVerificacion(ahora, esperaVerificacion));
        };
    }

    private Mono<Transferencia> guardar(Transferencia nueva) {
        return transferencias.actualizarSiNoEsFinal(nueva)
                .flatMap(aplicado -> aplicado ? Mono.just(nueva) : transferencias.buscarPorId(nueva.id()));
    }

    private Mono<Transferencia> rechazarConReverso(Transferencia t, String motivo, Instant ahora) {
        Transferencia rechazada = t.rechazar(motivo, ahora);
        ZoneId zona = reglas.zonaHoraria();
        return transacciones.ejecutar(() -> cuentas.buscarParaActualizar(t.cuentaOrigen())
                .flatMap(cuenta -> transferencias.actualizarSiNoEsFinal(rechazada)
                        .flatMap(aplicado -> {
                            if (!aplicado) {
                                return transferencias.buscarPorId(t.id());
                            }
                            log.info("transferencia rechazada id={} ref={} origen={} motivo={}; debito revertido",
                                    t.id(), t.referenciaRii(), t.cuentaOrigen(), motivo);
                            return cuentas.guardar(cuenta.revertirDebito(t.debito(), t.mesColombia(zona)))
                                    .then(acumulados.sumar(t.cuentaOrigen(), t.fechaColombia(zona), -t.monto().valor()))
                                    .thenReturn(rechazada);
                        })));
    }
}
