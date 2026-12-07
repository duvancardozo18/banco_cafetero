package co.bancocafetero.transferencias.domain.valor;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

public record ReferenciaRii(String valor) {

    public static final int LONGITUD = 20;
    private static final String PREFIJO = "BCS";
    private static final DateTimeFormatter FECHA = DateTimeFormatter.BASIC_ISO_DATE;
    private static final long MAX_SECUENCIA = 999_999_999L;

    public ReferenciaRii {
        Objects.requireNonNull(valor, "referencia RII");
        if (valor.length() != LONGITUD || !valor.startsWith(PREFIJO)) {
            throw new IllegalArgumentException("Referencia RII inválida");
        }
    }

    public static ReferenciaRii generar(LocalDate fechaColombia, long secuencia) {
        long sec = Math.floorMod(secuencia, MAX_SECUENCIA + 1);
        return new ReferenciaRii(PREFIJO + fechaColombia.format(FECHA) + String.format("%09d", sec));
    }

    public LocalDate fecha() {
        return LocalDate.parse(valor.substring(3, 11), FECHA);
    }

    @Override
    public String toString() {
        return valor;
    }
}
