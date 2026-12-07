package co.bancocafetero.transferencias.domain.modelo;

public sealed interface RespuestaRii {

    record Aceptada() implements RespuestaRii {
    }

    record Rechazada(String motivo) implements RespuestaRii {
    }

    record NoRecibida() implements RespuestaRii {
    }

    record SinRespuesta(String causa) implements RespuestaRii {
    }
}
