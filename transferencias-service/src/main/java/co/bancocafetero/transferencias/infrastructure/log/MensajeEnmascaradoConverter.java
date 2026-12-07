package co.bancocafetero.transferencias.infrastructure.log;

import ch.qos.logback.classic.pattern.MessageConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

public class MensajeEnmascaradoConverter extends MessageConverter {

    @Override
    public String convert(ILoggingEvent event) {
        return SaneadorDatosSensibles.sanear(super.convert(event));
    }
}
