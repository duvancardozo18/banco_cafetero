package co.bancocafetero.transferencias.infrastructure.rii;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

public class ProveedorClaveRii {

    private final String claveFija;
    private final Path archivo;
    private final Duration relectura;
    private final Clock clock;
    private volatile String cache;
    private volatile Instant leidaEn = Instant.EPOCH;

    public ProveedorClaveRii(String claveFija, String archivo, Duration relectura, Clock clock) {
        this.claveFija = claveFija;
        this.archivo = archivo == null || archivo.isBlank() ? null : Path.of(archivo);
        this.relectura = relectura == null ? Duration.ofMinutes(1) : relectura;
        this.clock = clock;
        if (this.archivo == null && (claveFija == null || claveFija.isBlank())) {
            throw new IllegalStateException("Falta la clave de la RII: defina RII_API_KEY o RII_API_KEY_FILE");
        }
    }

    public String claveActual() {
        if (archivo == null) {
            return claveFija;
        }
        Instant ahora = clock.instant();
        if (cache == null || ahora.isAfter(leidaEn.plus(relectura))) {
            try {
                cache = Files.readString(archivo).trim();
                leidaEn = ahora;
            } catch (IOException e) {
                if (cache == null) {
                    throw new UncheckedIOException("No se pudo leer la clave de la RII", e);
                }
            }
        }
        return cache;
    }
}
