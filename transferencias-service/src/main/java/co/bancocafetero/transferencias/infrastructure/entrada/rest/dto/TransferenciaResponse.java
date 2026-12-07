package co.bancocafetero.transferencias.infrastructure.entrada.rest.dto;

import co.bancocafetero.transferencias.domain.modelo.Transferencia;

import java.time.Instant;

public record TransferenciaResponse(
        String id,
        String estado,
        long monto,
        long gmf,
        long totalDebitado,
        String referenciaRii,
        Instant creada) {

    public static TransferenciaResponse de(Transferencia t) {
        return new TransferenciaResponse(t.id(), t.estado().name(), t.monto().valor(), t.gmf().valor(),
                t.totalDebitado().valor(), t.referenciaRii().valor(), t.creada());
    }
}
