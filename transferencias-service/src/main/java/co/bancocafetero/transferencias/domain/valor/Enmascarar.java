package co.bancocafetero.transferencias.domain.valor;

public final class Enmascarar {

    private Enmascarar() {
    }

    public static String ultimos4(String valor) {
        if (valor == null) {
            return "xxxx";
        }
        String digitos = valor.replaceAll("\\D", "");
        if (digitos.length() <= 4) {
            return "xxxx";
        }
        return "xxxx" + digitos.substring(digitos.length() - 4);
    }
}
