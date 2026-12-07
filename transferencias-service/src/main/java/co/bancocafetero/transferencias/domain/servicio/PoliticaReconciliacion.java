package co.bancocafetero.transferencias.domain.servicio;

import co.bancocafetero.transferencias.domain.modelo.Transferencia;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

public record PoliticaReconciliacion(Duration ventanaReenvio, Duration esperaVisibilidad, Duration umbralAlerta,
                                     ZoneId zona) {

    public enum Accion {
        REENVIAR,
        CONSULTAR
    }

    public PoliticaReconciliacion {
        Objects.requireNonNull(ventanaReenvio);
        Objects.requireNonNull(esperaVisibilidad);
        Objects.requireNonNull(umbralAlerta);
        Objects.requireNonNull(zona);
    }

    public static PoliticaReconciliacion porDefecto(ZoneId zona) {
        return new PoliticaReconciliacion(Duration.ofMinutes(3), Duration.ofSeconds(60), Duration.ofMinutes(4), zona);
    }

    public Accion siguienteAccion(Transferencia t, Instant ahora) {
        LocalDate hoy = LocalDate.ofInstant(ahora, zona);
        boolean mismoDia = t.referenciaRii().fecha().equals(hoy);
        boolean dentroDeVentana = Duration.between(t.creada(), ahora).compareTo(ventanaReenvio) < 0;
        return mismoDia && dentroDeVentana ? Accion.REENVIAR : Accion.CONSULTAR;
    }

    public boolean noRecibidaEsDefinitiva(Transferencia t, Instant ahora) {
        return t.ultimoEnvioRii() == null || !ahora.isBefore(t.ultimoEnvioRii().plus(esperaVisibilidad));
    }

    public boolean requiereAlerta(Transferencia t, Instant ahora) {
        return !t.esFinal() && Duration.between(t.creada(), ahora).compareTo(umbralAlerta) >= 0;
    }
}
