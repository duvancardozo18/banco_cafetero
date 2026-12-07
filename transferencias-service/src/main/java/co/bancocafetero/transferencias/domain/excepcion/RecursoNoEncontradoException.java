package co.bancocafetero.transferencias.domain.excepcion;

public class RecursoNoEncontradoException extends DominioException {

    public RecursoNoEncontradoException(String recurso) {
        super(recurso + " no encontrado");
    }
}
