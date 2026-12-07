package co.bancocafetero.transferencias.application.dto;

import co.bancocafetero.transferencias.domain.excepcion.SolicitudInvalidaException;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.IdempotencyKey;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

public record SolicitudTransferencia(
        Documento cliente,
        IdempotencyKey idempotencyKey,
        NumeroCuenta cuentaOrigen,
        String beneficiarioId,
        BigDecimal monto,
        String descripcion) {

    public static final int MAX_DESCRIPCION = 60;

    public SolicitudTransferencia {
        Objects.requireNonNull(cliente);
        Objects.requireNonNull(idempotencyKey);
        Objects.requireNonNull(cuentaOrigen);
        if (beneficiarioId == null || beneficiarioId.isBlank()) {
            throw new SolicitudInvalidaException("beneficiarioId requerido");
        }
        if (descripcion != null && descripcion.length() > MAX_DESCRIPCION) {
            throw new SolicitudInvalidaException("descripcion supera 60 caracteres");
        }
    }

    public String huella() {
        String montoNormalizado = monto == null ? "" : monto.stripTrailingZeros().toPlainString();
        String contenido = String.join("|", cuentaOrigen.valor(), beneficiarioId, montoNormalizado,
                descripcion == null ? "" : descripcion);
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(contenido.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
