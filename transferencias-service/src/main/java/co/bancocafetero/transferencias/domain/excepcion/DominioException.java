package co.bancocafetero.transferencias.domain.excepcion;

public abstract class DominioException extends RuntimeException {

    protected DominioException(String mensaje) {
        super(mensaje, null, false, false);
    }
}
