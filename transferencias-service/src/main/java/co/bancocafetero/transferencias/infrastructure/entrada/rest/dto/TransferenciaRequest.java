package co.bancocafetero.transferencias.infrastructure.entrada.rest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record TransferenciaRequest(
        @NotBlank String cuentaOrigen,
        @NotBlank String beneficiarioId,
        BigDecimal monto,
        @Size(max = 60) String descripcion) {
}
