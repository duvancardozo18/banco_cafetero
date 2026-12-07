package co.bancocafetero.transferencias.infrastructure.persistencia;

import co.bancocafetero.transferencias.application.puerto.GeneradorReferencias;
import co.bancocafetero.transferencias.domain.valor.ReferenciaRii;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.LocalDate;

@Component
public class GeneradorReferenciasR2dbc implements GeneradorReferencias {

    private final DatabaseClient db;

    public GeneradorReferenciasR2dbc(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<ReferenciaRii> siguiente(LocalDate fechaColombia) {
        return db.sql("SELECT nextval('seq_referencia_rii') AS n")
                .map((row, meta) -> row.get("n", Long.class))
                .one()
                .map(n -> ReferenciaRii.generar(fechaColombia, n));
    }
}
