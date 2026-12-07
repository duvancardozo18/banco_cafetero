package co.bancocafetero.transferencias.infrastructure.log;

import java.util.regex.Pattern;

public final class SaneadorDatosSensibles {

    private static final Pattern CUENTA_BANCO = Pattern.compile("\\b\\d{4}-\\d{4}-(\\d{4})\\b");
    private static final Pattern DOCUMENTO = Pattern.compile("\\b(CC|CE|NIT|TI|PP)\\s?\\d+(\\d{4})\\b");
    private static final Pattern DIGITOS_LARGOS = Pattern.compile("(?<![A-Za-z0-9-])\\d{6,}(\\d{4})(?![0-9])");

    private SaneadorDatosSensibles() {
    }

    public static String sanear(String texto) {
        if (texto == null || texto.isEmpty()) {
            return texto;
        }
        String r = CUENTA_BANCO.matcher(texto).replaceAll("xxxx$1");
        r = DOCUMENTO.matcher(r).replaceAll("$1 xxxx$2");
        return DIGITOS_LARGOS.matcher(r).replaceAll("xxxx$1");
    }
}
