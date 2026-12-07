package co.bancocafetero.transferencias.infrastructure.persistencia;

import co.bancocafetero.transferencias.application.puerto.CuentaRepositorio;
import co.bancocafetero.transferencias.domain.modelo.Cuenta;
import co.bancocafetero.transferencias.domain.modelo.EstadoCuenta;
import co.bancocafetero.transferencias.domain.modelo.TipoCuenta;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import co.bancocafetero.transferencias.domain.valor.Pesos;
import io.r2dbc.spi.Row;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

import java.time.YearMonth;

@Repository
public class CuentaR2dbcAdaptador implements CuentaRepositorio {

    private static final String SELECT = """
            SELECT numero, titular_documento, tipo, estado, saldo_disponible, exenta_gmf,
                   acumulado_exento_mes, mes_acumulado
            FROM cuenta WHERE numero = :numero""";

    private final DatabaseClient db;

    public CuentaR2dbcAdaptador(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Cuenta> buscar(NumeroCuenta numero) {
        return db.sql(SELECT).bind("numero", numero.valor())
                .map((row, meta) -> mapear(row))
                .one();
    }

    @Override
    public Mono<Cuenta> buscarParaActualizar(NumeroCuenta numero) {
        return db.sql(SELECT + " FOR UPDATE").bind("numero", numero.valor())
                .map((row, meta) -> mapear(row))
                .one();
    }

    @Override
    public Mono<Void> guardar(Cuenta cuenta) {
        return db.sql("""
                        UPDATE cuenta
                        SET saldo_disponible = :saldo, acumulado_exento_mes = :acumulado, mes_acumulado = :mes
                        WHERE numero = :numero""")
                .bind("saldo", cuenta.saldoDisponible().valor())
                .bind("acumulado", cuenta.acumuladoExentoMes().valor())
                .bind("mes", cuenta.mesAcumulado().toString())
                .bind("numero", cuenta.numero().valor())
                .fetch().rowsUpdated()
                .then();
    }

    private static Cuenta mapear(Row row) {
        return new Cuenta(
                NumeroCuenta.de(row.get("numero", String.class)),
                Documento.de(row.get("titular_documento", String.class)),
                TipoCuenta.valueOf(row.get("tipo", String.class)),
                EstadoCuenta.valueOf(row.get("estado", String.class)),
                Pesos.de(row.get("saldo_disponible", Long.class)),
                Boolean.TRUE.equals(row.get("exenta_gmf", Boolean.class)),
                Pesos.de(row.get("acumulado_exento_mes", Long.class)),
                YearMonth.parse(row.get("mes_acumulado", String.class)));
    }
}
