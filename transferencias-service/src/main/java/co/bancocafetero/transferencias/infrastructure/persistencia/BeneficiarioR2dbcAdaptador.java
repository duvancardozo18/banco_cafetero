package co.bancocafetero.transferencias.infrastructure.persistencia;

import co.bancocafetero.transferencias.application.puerto.BeneficiarioRepositorio;
import co.bancocafetero.transferencias.domain.modelo.Beneficiario;
import co.bancocafetero.transferencias.domain.valor.CuentaExterna;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

@Repository
public class BeneficiarioR2dbcAdaptador implements BeneficiarioRepositorio {

    private final DatabaseClient db;

    public BeneficiarioR2dbcAdaptador(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Beneficiario> buscar(String id) {
        return db.sql("""
                        SELECT id, cuenta_origen, banco_destino, cuenta_destino, documento_beneficiario
                        FROM beneficiario WHERE id = :id""")
                .bind("id", id)
                .map((row, meta) -> new Beneficiario(
                        row.get("id", String.class),
                        NumeroCuenta.de(row.get("cuenta_origen", String.class)),
                        new CuentaExterna(row.get("banco_destino", String.class), row.get("cuenta_destino", String.class)),
                        Documento.de(row.get("documento_beneficiario", String.class))))
                .one();
    }
}
