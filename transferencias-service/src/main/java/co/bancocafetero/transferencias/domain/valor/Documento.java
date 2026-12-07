package co.bancocafetero.transferencias.domain.valor;

import co.bancocafetero.transferencias.domain.excepcion.SolicitudInvalidaException;

import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record Documento(String tipo, String numero) {

    private static final Pattern FORMATO = Pattern.compile("^(CC|CE|NIT|TI|PP)\\s+(\\d{5,15})$");

    public Documento {
        Objects.requireNonNull(tipo, "tipo de documento");
        Objects.requireNonNull(numero, "numero de documento");
    }

    public static Documento de(String texto) {
        if (texto == null) {
            throw new SolicitudInvalidaException("Documento requerido");
        }
        Matcher m = FORMATO.matcher(texto.trim());
        if (!m.matches()) {
            throw new SolicitudInvalidaException("Documento con formato inválido");
        }
        return new Documento(m.group(1), m.group(2));
    }

    public String valor() {
        return tipo + " " + numero;
    }

    @Override
    public String toString() {
        return tipo + " " + Enmascarar.ultimos4(numero);
    }
}
