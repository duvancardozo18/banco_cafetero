package co.bancocafetero.transferencias.application.puerto;

public class IdempotenciaDuplicadaException extends RuntimeException {

    public IdempotenciaDuplicadaException() {
        super("Idempotency-Key ya registrada", null, false, false);
    }
}
