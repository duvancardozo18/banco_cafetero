package co.bancocafetero.transferencias.application.fakes;

import co.bancocafetero.transferencias.application.casouso.ConsultarSaldoUseCase;
import co.bancocafetero.transferencias.application.casouso.ConsultarTransferenciaUseCase;
import co.bancocafetero.transferencias.application.casouso.RealizarTransferenciaUseCase;
import co.bancocafetero.transferencias.application.casouso.ReconciliarTransferenciasUseCase;
import co.bancocafetero.transferencias.application.casouso.ResolutorTransferencia;
import co.bancocafetero.transferencias.application.dto.SolicitudTransferencia;
import co.bancocafetero.transferencias.application.puerto.GeneradorReferencias;
import co.bancocafetero.transferencias.domain.modelo.Beneficiario;
import co.bancocafetero.transferencias.domain.modelo.Cuenta;
import co.bancocafetero.transferencias.domain.modelo.EstadoCuenta;
import co.bancocafetero.transferencias.domain.modelo.EstadoTransferencia;
import co.bancocafetero.transferencias.domain.modelo.ReglasTransferencia;
import co.bancocafetero.transferencias.domain.modelo.TipoCuenta;
import co.bancocafetero.transferencias.domain.modelo.Transferencia;
import co.bancocafetero.transferencias.domain.servicio.PoliticaReconciliacion;
import co.bancocafetero.transferencias.domain.valor.CuentaExterna;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.IdempotencyKey;
import co.bancocafetero.transferencias.domain.valor.MontoTransferencia;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import co.bancocafetero.transferencias.domain.valor.Pesos;
import co.bancocafetero.transferencias.domain.valor.ReferenciaRii;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public class Escenario {

    public static final Instant AHORA = Instant.parse("2026-11-30T18:00:00Z");
    public static final LocalDate HOY = LocalDate.of(2026, 11, 30);

    public final RelojMutable reloj = new RelojMutable(AHORA);
    public final ReglasTransferencia reglas = ReglasTransferencia.vigentes2026();
    public final CuentasEnMemoria cuentas = new CuentasEnMemoria();
    public final BeneficiariosEnMemoria beneficiarios = new BeneficiariosEnMemoria();
    public final TransferenciasEnMemoria transferencias = new TransferenciasEnMemoria();
    public final AcumuladosEnMemoria acumulados = new AcumuladosEnMemoria();
    public final RiiFalsa rii = new RiiFalsa();
    public final TransaccionesEnMemoria transacciones = new TransaccionesEnMemoria(cuentas, acumulados, transferencias);
    public final PoliticaReconciliacion politica = PoliticaReconciliacion.porDefecto(reglas.zonaHoraria());

    private final AtomicLong secuencia = new AtomicLong(1000);
    private final AtomicLong ids = new AtomicLong(1);
    private final GeneradorReferencias referencias =
            fecha -> Mono.fromSupplier(() -> ReferenciaRii.generar(fecha, secuencia.incrementAndGet()));

    public final ResolutorTransferencia resolutor = new ResolutorTransferencia(transferencias, cuentas, acumulados,
            transacciones, reglas, Duration.ofSeconds(5), reloj);
    public final RealizarTransferenciaUseCase realizar = new RealizarTransferenciaUseCase(cuentas, beneficiarios,
            transferencias, acumulados, referencias, rii, transacciones, resolutor, reglas, reloj,
            () -> "TR-" + ids.getAndIncrement());
    public final ConsultarSaldoUseCase consultarSaldo = new ConsultarSaldoUseCase(cuentas, acumulados, reglas, reloj);
    public final ConsultarTransferenciaUseCase consultarTransferencia = new ConsultarTransferenciaUseCase(transferencias);
    public final ReconciliarTransferenciasUseCase reconciliar = new ReconciliarTransferenciasUseCase(transferencias,
            beneficiarios, rii, resolutor, politica, Duration.ofSeconds(15), 100, 4, reloj);

    public Escenario() {
        YearMonth nov = YearMonth.of(2026, 11);
        cuenta("0012-3456-7801", "CC 1094887123", TipoCuenta.AHORROS, EstadoCuenta.ACTIVA, 5_000_000, true, 17_900_000, nov);
        cuenta("0012-3456-7802", "CC 41923554", TipoCuenta.AHORROS, EstadoCuenta.ACTIVA, 2_000_000, false, 0, nov);
        cuenta("0012-3456-7803", "CC 1094901222", TipoCuenta.CORRIENTE, EstadoCuenta.ACTIVA, 30_000_000, false, 0, nov);
        cuenta("0012-3456-7804", "NIT 901234567", TipoCuenta.CORRIENTE, EstadoCuenta.ACTIVA, 250_000_000, false, 0, nov);
        cuenta("0012-3456-7805", "CC 24578001", TipoCuenta.AHORROS, EstadoCuenta.ACTIVA, 1_003_000, false, 0, nov);
        cuenta("0012-3456-7806", "CC 1097333444", TipoCuenta.AHORROS, EstadoCuenta.BLOQUEADA, 800_000, true, 0, nov);

        beneficiario("B-01", "0012-3456-7801", "1007", "55501234567", "CC 79555111");
        beneficiario("B-02", "0012-3456-7803", "1051", "77700112233", "CC 52888999");
        beneficiario("B-03", "0012-3456-7804", "1007", "55509876543", "NIT 900111222");
        beneficiario("B-04", "0012-3456-7805", "1013", "33300445566", "CC 1088777666");

        historica("T-01", 1, "0012-3456-7803", "B-02", 6_000_000, 24_000, EstadoTransferencia.EXITOSA, "2026-11-30T13:05:00Z");
        historica("T-02", 2, "0012-3456-7803", "B-02", 7_500_000, 30_000, EstadoTransferencia.EXITOSA, "2026-11-30T14:20:00Z");
        historica("T-03", 3, "0012-3456-7803", "B-02", 5_000_000, 20_000, EstadoTransferencia.EN_VERIFICACION, "2026-11-30T15:02:00Z");
        historica("T-04", 4, "0012-3456-7803", "B-02", 5_000_000, 20_000, EstadoTransferencia.RECHAZADA, "2026-11-30T15:40:00Z");
        historica("T-05", 5, "0012-3456-7803", "B-02", 4_000_000, 16_000, EstadoTransferencia.EXITOSA, "2026-11-30T03:50:00Z");
        historica("T-06", 6, "0012-3456-7801", "B-01", 1_500_000, 0, EstadoTransferencia.EXITOSA, "2026-11-30T12:00:00Z");
        historica("T-07", 7, "0012-3456-7804", "B-03", 12_000_000, 48_000, EstadoTransferencia.EXITOSA, "2026-11-30T16:10:00Z");
        historica("T-08", 8, "0012-3456-7805", "B-04", 200_000, 800, EstadoTransferencia.EXITOSA, "2026-11-30T16:30:00Z");
        historica("T-09", 9, "0012-3456-7804", "B-03", 3_000_000, 12_000, EstadoTransferencia.EXITOSA, "2026-11-30T17:05:00Z");
        historica("T-10", 10, "0012-3456-7801", "B-01", 300_000, 0, EstadoTransferencia.EXITOSA, "2026-11-30T17:20:00Z");
    }

    public SolicitudTransferencia solicitud(String cliente, String cuenta, String beneficiario, long monto) {
        return solicitud(cliente, cuenta, beneficiario, BigDecimal.valueOf(monto), UUID.randomUUID());
    }

    public SolicitudTransferencia solicitud(String cliente, String cuenta, String beneficiario, BigDecimal monto,
                                           UUID clave) {
        return new SolicitudTransferencia(Documento.de(cliente), new IdempotencyKey(clave), NumeroCuenta.de(cuenta),
                beneficiario, monto, "prueba");
    }

    public long saldo(String cuenta) {
        return cuentas.obtener(cuenta).saldoDisponible().valor();
    }

    public long transferidoHoy(String cuenta) {
        return acumulados.obtener(cuenta, HOY);
    }

    private void cuenta(String numero, String titular, TipoCuenta tipo, EstadoCuenta estado, long saldo,
                        boolean exenta, long acumulado, YearMonth mes) {
        cuentas.agregar(new Cuenta(NumeroCuenta.de(numero), Documento.de(titular), tipo, estado, Pesos.de(saldo),
                exenta, Pesos.de(acumulado), mes));
    }

    private void beneficiario(String id, String origen, String banco, String cuentaDestino, String documento) {
        beneficiarios.agregar(new Beneficiario(id, NumeroCuenta.de(origen), new CuentaExterna(banco, cuentaDestino),
                Documento.de(documento)));
    }

    private void historica(String id, long n, String origen, String beneficiario, long monto, long gmf,
                           EstadoTransferencia estado, String creadaUtc) {
        Instant creada = Instant.parse(creadaUtc);
        LocalDate dia = LocalDate.ofInstant(creada, reglas.zonaHoraria());
        Documento titular = cuentas.obtener(origen).titular();
        Instant proxima = estado.esFinal() ? null : creada.plusSeconds(30);
        transferencias.agregar(new Transferencia(id, null, null, titular, NumeroCuenta.de(origen), beneficiario,
                MontoTransferencia.reconstruir(monto), Pesos.de(gmf), null, estado, ReferenciaRii.generar(dia, n),
                null, creada, creada, 1, creada, proxima));
        if (estado != EstadoTransferencia.RECHAZADA) {
            acumulados.sumar(NumeroCuenta.de(origen), dia, monto).block();
        }
    }
}
