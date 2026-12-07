package co.bancocafetero.transferencias.domain.valor;

public record Pesos(long valor) implements Comparable<Pesos> {

    public static final Pesos CERO = new Pesos(0);

    public Pesos {
        if (valor < 0) {
            throw new IllegalArgumentException("Un valor en pesos no puede ser negativo");
        }
    }

    public static Pesos de(long valor) {
        return new Pesos(valor);
    }

    public Pesos mas(Pesos otro) {
        return new Pesos(Math.addExact(valor, otro.valor));
    }

    public Pesos menos(Pesos otro) {
        return new Pesos(Math.subtractExact(valor, otro.valor));
    }

    public Pesos menosHastaCero(Pesos otro) {
        return new Pesos(Math.max(0, valor - otro.valor));
    }

    public Pesos minimo(Pesos otro) {
        return valor <= otro.valor ? this : otro;
    }

    public boolean esMayorQue(Pesos otro) {
        return valor > otro.valor;
    }

    @Override
    public int compareTo(Pesos o) {
        return Long.compare(valor, o.valor);
    }

    @Override
    public String toString() {
        return Long.toString(valor);
    }
}
