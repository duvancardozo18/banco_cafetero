package co.bancocafetero.transferencias.infrastructure.configuracion;

import co.bancocafetero.transferencias.application.casouso.ConsultarSaldoUseCase;
import co.bancocafetero.transferencias.application.casouso.ConsultarTransferenciaUseCase;
import co.bancocafetero.transferencias.application.casouso.RealizarTransferenciaUseCase;
import co.bancocafetero.transferencias.application.casouso.ReconciliarTransferenciasUseCase;
import co.bancocafetero.transferencias.application.casouso.ResolutorTransferencia;
import co.bancocafetero.transferencias.application.puerto.AcumuladoDiarioRepositorio;
import co.bancocafetero.transferencias.application.puerto.BeneficiarioRepositorio;
import co.bancocafetero.transferencias.application.puerto.CuentaRepositorio;
import co.bancocafetero.transferencias.application.puerto.GeneradorReferencias;
import co.bancocafetero.transferencias.application.puerto.RedInterbancaria;
import co.bancocafetero.transferencias.application.puerto.TransferenciaRepositorio;
import co.bancocafetero.transferencias.application.puerto.Transacciones;
import co.bancocafetero.transferencias.domain.modelo.ReglasTransferencia;
import co.bancocafetero.transferencias.domain.servicio.PoliticaReconciliacion;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.util.UUID;

@Configuration
public class CasosDeUsoConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    public ReglasTransferencia reglasTransferencia(ReglasPropiedades propiedades) {
        return propiedades.aDominio();
    }

    @Bean
    public ResolutorTransferencia resolutorTransferencia(TransferenciaRepositorio transferencias,
                                                         CuentaRepositorio cuentas,
                                                         AcumuladoDiarioRepositorio acumulados,
                                                         Transacciones transacciones, ReglasTransferencia reglas,
                                                         ReconciliacionPropiedades reconciliacion, Clock clock) {
        return new ResolutorTransferencia(transferencias, cuentas, acumulados, transacciones, reglas,
                reconciliacion.esperaVerificacion(), clock);
    }

    @Bean
    public RealizarTransferenciaUseCase realizarTransferenciaUseCase(
            CuentaRepositorio cuentas, BeneficiarioRepositorio beneficiarios, TransferenciaRepositorio transferencias,
            AcumuladoDiarioRepositorio acumulados, GeneradorReferencias referencias, RedInterbancaria rii,
            Transacciones transacciones, ResolutorTransferencia resolutor, ReglasTransferencia reglas, Clock clock) {
        return new RealizarTransferenciaUseCase(cuentas, beneficiarios, transferencias, acumulados, referencias, rii,
                transacciones, resolutor, reglas, clock, () -> UUID.randomUUID().toString());
    }

    @Bean
    public ConsultarTransferenciaUseCase consultarTransferenciaUseCase(TransferenciaRepositorio transferencias) {
        return new ConsultarTransferenciaUseCase(transferencias);
    }

    @Bean
    public ConsultarSaldoUseCase consultarSaldoUseCase(CuentaRepositorio cuentas, AcumuladoDiarioRepositorio acumulados,
                                                       ReglasTransferencia reglas, Clock clock) {
        return new ConsultarSaldoUseCase(cuentas, acumulados, reglas, clock);
    }

    @Bean
    public ReconciliarTransferenciasUseCase reconciliarTransferenciasUseCase(
            TransferenciaRepositorio transferencias, BeneficiarioRepositorio beneficiarios, RedInterbancaria rii,
            ResolutorTransferencia resolutor, ReglasTransferencia reglas, ReconciliacionPropiedades p, Clock clock) {
        PoliticaReconciliacion politica = new PoliticaReconciliacion(p.ventanaReenvio(), p.esperaVisibilidad(),
                p.umbralAlerta(), reglas.zonaHoraria());
        return new ReconciliarTransferenciasUseCase(transferencias, beneficiarios, rii, resolutor, politica,
                p.lease(), p.tamanoLote(), p.concurrencia(), clock);
    }
}
