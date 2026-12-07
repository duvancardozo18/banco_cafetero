package co.bancocafetero.transferencias.application.puerto;

public class RedInterbancariaNoDisponibleException extends RuntimeException {

    public RedInterbancariaNoDisponibleException() {
        super("La Red Interbancaria Inmediata no está disponible", null, false, false);
    }
}
