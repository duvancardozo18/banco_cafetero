package co.bancocafetero.transferencias.domain.excepcion;

public class ConflictoIdempotenciaException extends DominioException {

    public ConflictoIdempotenciaException() {
        super("La Idempotency-Key ya se usó con una solicitud diferente");
    }
}
