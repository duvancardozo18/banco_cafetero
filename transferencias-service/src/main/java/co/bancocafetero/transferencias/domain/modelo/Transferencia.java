package co.bancocafetero.transferencias.domain.modelo;

import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.IdempotencyKey;
import co.bancocafetero.transferencias.domain.valor.MontoTransferencia;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import co.bancocafetero.transferencias.domain.valor.Pesos;
import co.bancocafetero.transferencias.domain.valor.ReferenciaRii;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Objects;

public record Transferencia(
        String id,
        IdempotencyKey idempotencyKey,
        String huellaSolicitud,
        Documento documentoCliente,
        NumeroCuenta cuentaOrigen,
        String beneficiarioId,
        MontoTransferencia monto,
        Pesos gmf,
        String descripcion,
        EstadoTransferencia estado,
        ReferenciaRii referenciaRii,
        String motivoRechazo,
        Instant creada,
        Instant actualizada,
        int intentosRii,
        Instant ultimoEnvioRii,
        Instant proximaVerificacion) {

    public static final Duration GRACIA_EN_PROCESO = Duration.ofSeconds(30);

    public Transferencia {
        Objects.requireNonNull(id);
        Objects.requireNonNull(documentoCliente);
        Objects.requireNonNull(cuentaOrigen);
        Objects.requireNonNull(beneficiarioId);
        Objects.requireNonNull(monto);
        Objects.requireNonNull(gmf);
        Objects.requireNonNull(estado);
        Objects.requireNonNull(referenciaRii);
        Objects.requireNonNull(creada);
        Objects.requireNonNull(actualizada);
    }

    public static Transferencia nueva(String id, IdempotencyKey key, String huella, Documento cliente,
                                      NumeroCuenta origen, String beneficiarioId, Debito debito,
                                      String descripcion, ReferenciaRii referencia, Instant ahora) {
        return new Transferencia(id, key, huella, cliente, origen, beneficiarioId, debito.monto(), debito.gmf(),
                descripcion, EstadoTransferencia.EN_PROCESO, referencia, null, ahora, ahora,
                1, ahora, ahora.plus(GRACIA_EN_PROCESO));
    }

    public Pesos totalDebitado() {
        return monto.pesos().mas(gmf);
    }

    public Debito debito() {
        return new Debito(monto, gmf, Pesos.CERO);
    }

    public LocalDate fechaColombia(ZoneId zona) {
        return LocalDate.ofInstant(creada, zona);
    }

    public YearMonth mesColombia(ZoneId zona) {
        return YearMonth.from(fechaColombia(zona));
    }

    public boolean esFinal() {
        return estado.esFinal();
    }

    public Transferencia confirmar(Instant ahora) {
        exigirNoFinal();
        return copia(EstadoTransferencia.EXITOSA, null, ahora, intentosRii, ultimoEnvioRii, null);
    }

    public Transferencia rechazar(String motivo, Instant ahora) {
        exigirNoFinal();
        return copia(EstadoTransferencia.RECHAZADA, motivo, ahora, intentosRii, ultimoEnvioRii, null);
    }

    public Transferencia marcarEnVerificacion(Instant ahora, Duration espera) {
        exigirNoFinal();
        return copia(EstadoTransferencia.EN_VERIFICACION, null, ahora, intentosRii, ultimoEnvioRii, ahora.plus(espera));
    }

    public Transferencia registrarReenvio(Instant ahora) {
        exigirNoFinal();
        return copia(estado, null, ahora, intentosRii + 1, ahora, proximaVerificacion);
    }

    private void exigirNoFinal() {
        if (estado.esFinal()) {
            throw new IllegalStateException("La transferencia " + id + " ya está en estado final " + estado);
        }
    }

    private Transferencia copia(EstadoTransferencia nuevoEstado, String motivo, Instant ahora, int intentos,
                                Instant ultimoEnvio, Instant proxima) {
        return new Transferencia(id, idempotencyKey, huellaSolicitud, documentoCliente, cuentaOrigen, beneficiarioId,
                monto, gmf, descripcion, nuevoEstado, referenciaRii, motivo, creada, ahora, intentos, ultimoEnvio,
                proxima);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Transferencia otra && id.equals(otra.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }
}
