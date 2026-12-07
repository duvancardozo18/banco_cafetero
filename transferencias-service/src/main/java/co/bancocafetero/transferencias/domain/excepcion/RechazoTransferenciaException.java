package co.bancocafetero.transferencias.domain.excepcion;

public class RechazoTransferenciaException extends DominioException {

    private final CodigoRechazo codigo;

    public RechazoTransferenciaException(CodigoRechazo codigo) {
        super("Transferencia rechazada: " + codigo);
        this.codigo = codigo;
    }

    public CodigoRechazo codigo() {
        return codigo;
    }
}
