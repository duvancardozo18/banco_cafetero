package co.bancocafetero.transferencias.domain.valor;

import co.bancocafetero.transferencias.domain.excepcion.SolicitudInvalidaException;

import java.util.Objects;
import java.util.regex.Pattern;

public record NumeroCuenta(String valor) {

    private static final Pattern FORMATO = Pattern.compile("\\d{4}-\\d{4}-\\d{4}");

    public NumeroCuenta {
        Objects.requireNonNull(valor, "numero de cuenta");
        if (!FORMATO.matcher(valor).matches()) {
            throw new SolicitudInvalidaException("Número de cuenta con formato inválido");
        }
    }

    public static NumeroCuenta de(String valor) {
        return new NumeroCuenta(valor);
    }

    public String enmascarado() {
        return Enmascarar.ultimos4(valor);
    }

    @Override
    public String toString() {
        return enmascarado();
    }
}
