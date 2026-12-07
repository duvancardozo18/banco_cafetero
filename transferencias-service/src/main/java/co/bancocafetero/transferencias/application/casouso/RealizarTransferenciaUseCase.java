package co.bancocafetero.transferencias.application.casouso;

import co.bancocafetero.transferencias.application.dto.SolicitudTransferencia;
import co.bancocafetero.transferencias.application.puerto.AcumuladoDiarioRepositorio;
import co.bancocafetero.transferencias.application.puerto.BeneficiarioRepositorio;
import co.bancocafetero.transferencias.application.puerto.CuentaRepositorio;
import co.bancocafetero.transferencias.application.puerto.GeneradorReferencias;
import co.bancocafetero.transferencias.application.puerto.IdempotenciaDuplicadaException;
import co.bancocafetero.transferencias.application.puerto.RedInterbancaria;
import co.bancocafetero.transferencias.application.puerto.RedInterbancariaNoDisponibleException;
import co.bancocafetero.transferencias.application.puerto.TransferenciaRepositorio;
import co.bancocafetero.transferencias.application.puerto.Transacciones;
import co.bancocafetero.transferencias.domain.excepcion.AccesoDenegadoException;
import co.bancocafetero.transferencias.domain.excepcion.CodigoRechazo;
import co.bancocafetero.transferencias.domain.excepcion.ConflictoIdempotenciaException;
import co.bancocafetero.transferencias.domain.excepcion.RechazoTransferenciaException;
import co.bancocafetero.transferencias.domain.modelo.Beneficiario;
import co.bancocafetero.transferencias.domain.modelo.Debito;
import co.bancocafetero.transferencias.domain.modelo.OrdenRii;
import co.bancocafetero.transferencias.domain.modelo.ReglasTransferencia;
import co.bancocafetero.transferencias.domain.modelo.Transferencia;
import co.bancocafetero.transferencias.domain.valor.MontoTransferencia;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Objects;
import java.util.function.Supplier;

public class RealizarTransferenciaUseCase {

    private static final Logger log = LoggerFactory.getLogger(RealizarTransferenciaUseCase.class);

    private final CuentaRepositorio cuentas;
    private final BeneficiarioRepositorio beneficiarios;
    private final TransferenciaRepositorio transferencias;
    private final AcumuladoDiarioRepositorio acumulados;
    private final GeneradorReferencias referencias;
    private final RedInterbancaria rii;
    private final Transacciones transacciones;
    private final ResolutorTransferencia resolutor;
    private final ReglasTransferencia reglas;
    private final Clock clock;
    private final Supplier<String> generadorId;

    public RealizarTransferenciaUseCase(CuentaRepositorio cuentas, BeneficiarioRepositorio beneficiarios,
                                        TransferenciaRepositorio transferencias, AcumuladoDiarioRepositorio acumulados,
                                        GeneradorReferencias referencias, RedInterbancaria rii,
                                        Transacciones transacciones, ResolutorTransferencia resolutor,
                                        ReglasTransferencia reglas, Clock clock, Supplier<String> generadorId) {
        this.cuentas = cuentas;
        this.beneficiarios = beneficiarios;
        this.transferencias = transferencias;
        this.acumulados = acumulados;
        this.referencias = referencias;
        this.rii = rii;
        this.transacciones = transacciones;
        this.resolutor = resolutor;
        this.reglas = reglas;
        this.clock = clock;
        this.generadorId = generadorId;
    }

    public Mono<Transferencia> ejecutar(SolicitudTransferencia solicitud) {
        return transferencias.buscarPorIdempotencia(solicitud.cliente(), solicitud.idempotencyKey())
                .map(existente -> repetida(existente, solicitud))
                .switchIfEmpty(Mono.defer(() -> nueva(solicitud)));
    }

    private Transferencia repetida(Transferencia existente, SolicitudTransferencia solicitud) {
        if (!Objects.equals(existente.huellaSolicitud(), solicitud.huella())) {
            throw new ConflictoIdempotenciaException();
        }
        log.info("idempotencia clave existente id={} estado={} origen={}",
                existente.id(), existente.estado(), existente.cuentaOrigen());
        return existente;
    }

    private Mono<Transferencia> nueva(SolicitudTransferencia solicitud) {
        if (!rii.disponible()) {
            return Mono.error(new RedInterbancariaNoDisponibleException());
        }
        Instant ahora = clock.instant();
        return Mono.fromCallable(() -> MontoTransferencia.de(solicitud.monto(), reglas))
                .flatMap(monto -> transacciones.ejecutar(() -> reservar(solicitud, monto, ahora)))
                .flatMap(reserva -> rii.enviar(OrdenRii.de(reserva.transferencia(), reserva.beneficiario()))
                        .flatMap(respuesta -> resolutor.aplicar(reserva.transferencia(), respuesta)))
                .onErrorResume(IdempotenciaDuplicadaException.class,
                        e -> transferencias.buscarPorIdempotencia(solicitud.cliente(), solicitud.idempotencyKey())
                                .map(existente -> repetida(existente, solicitud)));
    }

    private Mono<Reserva> reservar(SolicitudTransferencia s, MontoTransferencia monto, Instant ahora) {
        LocalDate hoy = LocalDate.ofInstant(ahora, reglas.zonaHoraria());
        YearMonth mes = YearMonth.from(hoy);
        return cuentas.buscarParaActualizar(s.cuentaOrigen())
                .switchIfEmpty(Mono.error(AccesoDenegadoException::new))
                .flatMap(cuenta -> {
                    if (!cuenta.perteneceA(s.cliente())) {
                        return Mono.<Reserva>error(new AccesoDenegadoException());
                    }
                    cuenta.verificarActiva();
                    return beneficiarios.buscar(s.beneficiarioId())
                            .filter(b -> b.estaInscritoPara(cuenta.numero()))
                            .switchIfEmpty(Mono.error(
                                    () -> new RechazoTransferenciaException(CodigoRechazo.BENEFICIARIO_NO_INSCRITO)))
                            .flatMap(beneficiario -> acumulados.obtener(cuenta.numero(), hoy)
                                    .flatMap(transferidoHoy -> {
                                        Debito debito = cuenta.prepararDebito(monto, transferidoHoy, mes, reglas);
                                        return referencias.siguiente(hoy).flatMap(referencia -> {
                                            Transferencia t = Transferencia.nueva(generadorId.get(),
                                                    s.idempotencyKey(), s.huella(), s.cliente(), cuenta.numero(),
                                                    beneficiario.id(), debito, s.descripcion(), referencia, ahora);
                                            return cuentas.guardar(cuenta.aplicarDebito(debito, mes))
                                                    .then(acumulados.sumar(cuenta.numero(), hoy, monto.valor()))
                                                    .then(transferencias.insertar(t))
                                                    .map(guardada -> new Reserva(guardada, beneficiario));
                                        });
                                    }));
                });
    }

    private record Reserva(Transferencia transferencia, Beneficiario beneficiario) {
    }
}
