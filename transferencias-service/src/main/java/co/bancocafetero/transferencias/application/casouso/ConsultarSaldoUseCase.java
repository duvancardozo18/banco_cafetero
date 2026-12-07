package co.bancocafetero.transferencias.application.casouso;

import co.bancocafetero.transferencias.application.dto.SaldoCuenta;
import co.bancocafetero.transferencias.application.puerto.AcumuladoDiarioRepositorio;
import co.bancocafetero.transferencias.application.puerto.CuentaRepositorio;
import co.bancocafetero.transferencias.domain.excepcion.AccesoDenegadoException;
import co.bancocafetero.transferencias.domain.modelo.ReglasTransferencia;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;

public class ConsultarSaldoUseCase {

    private final CuentaRepositorio cuentas;
    private final AcumuladoDiarioRepositorio acumulados;
    private final ReglasTransferencia reglas;
    private final Clock clock;

    public ConsultarSaldoUseCase(CuentaRepositorio cuentas, AcumuladoDiarioRepositorio acumulados,
                                 ReglasTransferencia reglas, Clock clock) {
        this.cuentas = cuentas;
        this.acumulados = acumulados;
        this.reglas = reglas;
        this.clock = clock;
    }

    public Mono<SaldoCuenta> ejecutar(NumeroCuenta numero, Documento cliente) {
        LocalDate hoy = LocalDate.ofInstant(clock.instant(), reglas.zonaHoraria());
        YearMonth mes = YearMonth.from(hoy);
        return cuentas.buscar(numero)
                .filter(cuenta -> cuenta.perteneceA(cliente))
                .switchIfEmpty(Mono.error(AccesoDenegadoException::new))
                .flatMap(cuenta -> acumulados.obtener(cuenta.numero(), hoy)
                        .map(transferidoHoy -> SaldoCuenta.de(cuenta, transferidoHoy, mes, reglas)));
    }
}
