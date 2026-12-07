package co.bancocafetero.transferencias.infrastructure.rii;

public record OrdenRiiRequest(
        String referencia,
        String bancoDestino,
        String cuentaDestino,
        String documentoBeneficiario,
        long monto) {

    @Override
    public String toString() {
        return "OrdenRiiRequest[referencia=" + referencia + ", bancoDestino=" + bancoDestino + ", monto=" + monto + "]";
    }
}
