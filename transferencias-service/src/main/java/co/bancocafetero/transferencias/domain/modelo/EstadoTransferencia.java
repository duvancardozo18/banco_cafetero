package co.bancocafetero.transferencias.domain.modelo;

public enum EstadoTransferencia {
    EN_PROCESO,
    EN_VERIFICACION,
    EXITOSA,
    RECHAZADA;

    public boolean esFinal() {
        return this == EXITOSA || this == RECHAZADA;
    }
}
