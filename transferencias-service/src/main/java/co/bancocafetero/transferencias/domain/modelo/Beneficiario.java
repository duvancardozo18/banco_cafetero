package co.bancocafetero.transferencias.domain.modelo;

import co.bancocafetero.transferencias.domain.valor.CuentaExterna;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;

import java.util.Objects;

public record Beneficiario(String id, NumeroCuenta cuentaOrigen, CuentaExterna destino, Documento documento) {

    public Beneficiario {
        Objects.requireNonNull(id);
        Objects.requireNonNull(cuentaOrigen);
        Objects.requireNonNull(destino);
        Objects.requireNonNull(documento);
    }

    public boolean estaInscritoPara(NumeroCuenta origen) {
        return cuentaOrigen.equals(origen);
    }
}
