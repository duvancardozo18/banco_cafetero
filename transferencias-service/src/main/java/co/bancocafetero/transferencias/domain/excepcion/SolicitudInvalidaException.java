package co.bancocafetero.transferencias.domain.excepcion;

public class SolicitudInvalidaException extends DominioException {

    public SolicitudInvalidaException(String mensaje) {
        super(mensaje);
    }
}
