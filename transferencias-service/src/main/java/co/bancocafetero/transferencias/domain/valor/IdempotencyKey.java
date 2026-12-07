package co.bancocafetero.transferencias.domain.valor;

import co.bancocafetero.transferencias.domain.excepcion.SolicitudInvalidaException;

import java.util.Objects;
import java.util.UUID;

public record IdempotencyKey(UUID valor) {

    public IdempotencyKey {
        Objects.requireNonNull(valor, "idempotency key");
    }

    public static IdempotencyKey de(String texto) {
        if (texto == null || texto.isBlank()) {
            throw new SolicitudInvalidaException("Idempotency-Key requerido");
        }
        try {
            return new IdempotencyKey(UUID.fromString(texto.trim()));
        } catch (IllegalArgumentException e) {
            throw new SolicitudInvalidaException("Idempotency-Key debe ser un UUID");
        }
    }

    @Override
    public String toString() {
        return valor.toString();
    }
}
