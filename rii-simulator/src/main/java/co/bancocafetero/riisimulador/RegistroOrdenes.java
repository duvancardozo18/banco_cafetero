package co.bancocafetero.riisimulador;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class RegistroOrdenes {

    public record Orden(String referencia, LocalDate dia, String estado, String motivo, Instant recibida) {
    }

    public record ResultadoRegistro(Orden orden, boolean duplicada) {
    }

    private final Map<String, Orden> ordenes = new ConcurrentHashMap<>();
    private final Duration retrasoVisibilidad;
    private final ZoneId zona;
    private final Clock clock;

    public RegistroOrdenes(Duration retrasoVisibilidad, ZoneId zona, Clock clock) {
        this.retrasoVisibilidad = retrasoVisibilidad;
        this.zona = zona;
        this.clock = clock;
    }

    public ResultadoRegistro registrar(String referencia, String estado, String motivo) {
        Instant ahora = clock.instant();
        LocalDate hoy = LocalDate.ofInstant(ahora, zona);
        Orden nueva = new Orden(referencia, hoy, estado, motivo, ahora);
        Orden previa = ordenes.putIfAbsent(clave(hoy, referencia), nueva);
        return previa == null ? new ResultadoRegistro(nueva, false) : new ResultadoRegistro(previa, true);
    }

    public Optional<Orden> consultar(String referencia) {
        Instant ahora = clock.instant();
        LocalDate hoy = LocalDate.ofInstant(ahora, zona);
        Orden orden = ordenes.getOrDefault(clave(hoy, referencia), ordenes.get(clave(hoy.minusDays(1), referencia)));
        if (orden == null || ahora.isBefore(orden.recibida().plus(retrasoVisibilidad))) {
            return Optional.empty();
        }
        return Optional.of(orden);
    }

    private static String clave(LocalDate dia, String referencia) {
        return dia + "|" + referencia;
    }
}
