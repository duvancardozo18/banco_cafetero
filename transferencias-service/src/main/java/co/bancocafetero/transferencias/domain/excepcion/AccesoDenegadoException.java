package co.bancocafetero.transferencias.domain.excepcion;

public class AccesoDenegadoException extends DominioException {

    public AccesoDenegadoException() {
        super("La cuenta no pertenece al cliente");
    }
}
