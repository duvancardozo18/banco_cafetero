package co.bancocafetero.transferencias.domain.excepcion;

public enum CodigoRechazo {
    CUENTA_NO_ACTIVA,
    BENEFICIARIO_NO_INSCRITO,
    MONTO_INVALIDO,
    SALDO_INSUFICIENTE,
    TOPE_DIARIO_EXCEDIDO
}
