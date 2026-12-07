package co.bancocafetero.transferencias.infrastructure.persistencia;

import co.bancocafetero.transferencias.application.puerto.IdempotenciaDuplicadaException;
import co.bancocafetero.transferencias.application.puerto.TransferenciaRepositorio;
import co.bancocafetero.transferencias.domain.modelo.EstadoTransferencia;
import co.bancocafetero.transferencias.domain.modelo.Transferencia;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.IdempotencyKey;
import co.bancocafetero.transferencias.domain.valor.MontoTransferencia;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import co.bancocafetero.transferencias.domain.valor.Pesos;
import co.bancocafetero.transferencias.domain.valor.ReferenciaRii;
import io.r2dbc.spi.Row;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.UUID;

@Repository
public class TransferenciaR2dbcAdaptador implements TransferenciaRepositorio {

    private static final String COLUMNAS = """
            id, idempotency_key, hash_solicitud, documento_cliente, cuenta_origen, beneficiario_id, monto, gmf,
            descripcion, estado, referencia_rii, motivo_rechazo, creada_utc, actualizada_utc, intentos_rii,
            ultimo_envio_rii, proxima_verificacion""";

    private static final String RESTRICCION_IDEMPOTENCIA = "ux_transferencia_idempotencia";

    private final DatabaseClient db;

    public TransferenciaR2dbcAdaptador(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Transferencia> buscarPorId(String id) {
        return db.sql("SELECT " + COLUMNAS + " FROM transferencia WHERE id = :id")
                .bind("id", id)
                .map((row, meta) -> mapear(row))
                .one();
    }

    @Override
    public Mono<Transferencia> buscarPorIdempotencia(Documento cliente, IdempotencyKey key) {
        return db.sql("SELECT " + COLUMNAS
                        + " FROM transferencia WHERE documento_cliente = :cliente AND idempotency_key = :clave")
                .bind("cliente", cliente.valor())
                .bind("clave", key.valor())
                .map((row, meta) -> mapear(row))
                .one();
    }

    @Override
    public Mono<Transferencia> insertar(Transferencia t) {
        GenericExecuteSpec spec = db.sql("INSERT INTO transferencia (" + COLUMNAS + """
                        ) VALUES (:id, :clave, :hash, :cliente, :origen, :beneficiario, :monto, :gmf, :descripcion,
                                  :estado, :referencia, :motivo, :creada, :actualizada, :intentos, :ultimoEnvio,
                                  :proxima)""")
                .bind("id", t.id())
                .bind("cliente", t.documentoCliente().valor())
                .bind("origen", t.cuentaOrigen().valor())
                .bind("beneficiario", t.beneficiarioId())
                .bind("monto", t.monto().valor())
                .bind("gmf", t.gmf().valor())
                .bind("estado", t.estado().name())
                .bind("referencia", t.referenciaRii().valor())
                .bind("creada", t.creada())
                .bind("actualizada", t.actualizada())
                .bind("intentos", t.intentosRii());
        spec = nullable(spec, "clave", t.idempotencyKey() == null ? null : t.idempotencyKey().valor(), UUID.class);
        spec = nullable(spec, "hash", t.huellaSolicitud(), String.class);
        spec = nullable(spec, "descripcion", t.descripcion(), String.class);
        spec = nullable(spec, "motivo", t.motivoRechazo(), String.class);
        spec = nullable(spec, "ultimoEnvio", t.ultimoEnvioRii(), Instant.class);
        spec = nullable(spec, "proxima", t.proximaVerificacion(), Instant.class);
        return spec.fetch().rowsUpdated()
                .thenReturn(t)
                .onErrorMap(DataIntegrityViolationException.class,
                        e -> esViolacionIdempotencia(e) ? new IdempotenciaDuplicadaException() : e);
    }

    @Override
    public Mono<Boolean> actualizarSiNoEsFinal(Transferencia t) {
        GenericExecuteSpec spec = db.sql("""
                        UPDATE transferencia
                        SET estado = :estado, motivo_rechazo = :motivo, actualizada_utc = :actualizada,
                            intentos_rii = :intentos, ultimo_envio_rii = :ultimoEnvio, proxima_verificacion = :proxima
                        WHERE id = :id AND estado IN ('EN_PROCESO', 'EN_VERIFICACION')""")
                .bind("id", t.id())
                .bind("estado", t.estado().name())
                .bind("actualizada", t.actualizada())
                .bind("intentos", t.intentosRii());
        spec = nullable(spec, "motivo", t.motivoRechazo(), String.class);
        spec = nullable(spec, "ultimoEnvio", t.ultimoEnvioRii(), Instant.class);
        spec = nullable(spec, "proxima", t.proximaVerificacion(), Instant.class);
        return spec.fetch().rowsUpdated().map(filas -> filas == 1);
    }

    @Override
    public Flux<Transferencia> reclamarPendientes(Instant ahora, Instant hasta, int limite) {
        return db.sql("""
                        UPDATE transferencia SET proxima_verificacion = :hasta
                        WHERE id IN (
                            SELECT id FROM transferencia
                            WHERE estado IN ('EN_PROCESO', 'EN_VERIFICACION') AND proxima_verificacion <= :ahora
                            ORDER BY proxima_verificacion
                            LIMIT :limite
                            FOR UPDATE SKIP LOCKED)
                        RETURNING\s""" + COLUMNAS)
                .bind("hasta", hasta)
                .bind("ahora", ahora)
                .bind("limite", limite)
                .map((row, meta) -> mapear(row))
                .all();
    }

    private static boolean esViolacionIdempotencia(DataIntegrityViolationException e) {
        return e.getMessage() != null && e.getMessage().contains(RESTRICCION_IDEMPOTENCIA);
    }

    private static GenericExecuteSpec nullable(GenericExecuteSpec spec, String nombre, Object valor, Class<?> tipo) {
        return valor == null ? spec.bindNull(nombre, tipo) : spec.bind(nombre, valor);
    }

    private static Transferencia mapear(Row row) {
        UUID clave = row.get("idempotency_key", UUID.class);
        return new Transferencia(
                row.get("id", String.class),
                clave == null ? null : new IdempotencyKey(clave),
                row.get("hash_solicitud", String.class),
                Documento.de(row.get("documento_cliente", String.class)),
                NumeroCuenta.de(row.get("cuenta_origen", String.class)),
                row.get("beneficiario_id", String.class),
                MontoTransferencia.reconstruir(row.get("monto", Long.class)),
                Pesos.de(row.get("gmf", Long.class)),
                row.get("descripcion", String.class),
                EstadoTransferencia.valueOf(row.get("estado", String.class)),
                new ReferenciaRii(row.get("referencia_rii", String.class)),
                row.get("motivo_rechazo", String.class),
                row.get("creada_utc", Instant.class),
                row.get("actualizada_utc", Instant.class),
                row.get("intentos_rii", Integer.class),
                row.get("ultimo_envio_rii", Instant.class),
                row.get("proxima_verificacion", Instant.class));
    }
}
