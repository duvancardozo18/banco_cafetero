package co.bancocafetero.transferencias.infrastructure.persistencia;

import co.bancocafetero.transferencias.application.puerto.AcumuladoDiarioRepositorio;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import co.bancocafetero.transferencias.domain.valor.Pesos;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

import java.time.LocalDate;

@Repository
public class AcumuladoDiarioR2dbcAdaptador implements AcumuladoDiarioRepositorio {

    private final DatabaseClient db;

    public AcumuladoDiarioR2dbcAdaptador(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Pesos> obtener(NumeroCuenta cuenta, LocalDate fechaColombia) {
        return db.sql("SELECT monto_total FROM acumulado_diario WHERE cuenta_origen = :cuenta AND fecha = :fecha")
                .bind("cuenta", cuenta.valor())
                .bind("fecha", fechaColombia)
                .map((row, meta) -> Pesos.de(row.get("monto_total", Long.class)))
                .one()
                .defaultIfEmpty(Pesos.CERO);
    }

    @Override
    public Mono<Void> sumar(NumeroCuenta cuenta, LocalDate fechaColombia, long delta) {
        return db.sql("""
                        INSERT INTO acumulado_diario (cuenta_origen, fecha, monto_total)
                        VALUES (:cuenta, :fecha, :delta)
                        ON CONFLICT (cuenta_origen, fecha)
                        DO UPDATE SET monto_total = acumulado_diario.monto_total + EXCLUDED.monto_total""")
                .bind("cuenta", cuenta.valor())
                .bind("fecha", fechaColombia)
                .bind("delta", delta)
                .fetch().rowsUpdated()
                .then();
    }
}
