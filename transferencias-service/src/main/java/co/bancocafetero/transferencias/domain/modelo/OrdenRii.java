package co.bancocafetero.transferencias.domain.modelo;

import co.bancocafetero.transferencias.domain.valor.CuentaExterna;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.MontoTransferencia;
import co.bancocafetero.transferencias.domain.valor.ReferenciaRii;

public record OrdenRii(ReferenciaRii referencia, CuentaExterna destino, Documento documentoBeneficiario,
                       MontoTransferencia monto) {

    public static OrdenRii de(Transferencia transferencia, Beneficiario beneficiario) {
        return new OrdenRii(transferencia.referenciaRii(), beneficiario.destino(), beneficiario.documento(),
                transferencia.monto());
    }
}
