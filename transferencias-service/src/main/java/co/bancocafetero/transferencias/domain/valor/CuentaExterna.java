package co.bancocafetero.transferencias.domain.valor;

import java.util.Objects;

public record CuentaExterna(String banco, String numero) {

    public CuentaExterna {
        Objects.requireNonNull(banco, "banco destino");
        Objects.requireNonNull(numero, "cuenta destino");
    }

    @Override
    public String toString() {
        return banco + "/" + Enmascarar.ultimos4(numero);
    }
}
