package co.bancocafetero.riisimulador;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@RestController
@RequestMapping("/rii/v2/ordenes")
public class OrdenesController {

    private static final Logger log = LoggerFactory.getLogger(OrdenesController.class);

    public record OrdenRequest(String referencia, String bancoDestino, String cuentaDestino,
                               String documentoBeneficiario, Long monto) {
    }

    public record OrdenResponse(String referencia, String estado, String motivo) {
    }

    private final RegistroOrdenes registro;
    private final SimuladorPropiedades p;

    public OrdenesController(RegistroOrdenes registro, SimuladorPropiedades propiedades) {
        this.registro = registro;
        this.p = propiedades;
    }

    @PostMapping
    public Mono<ResponseEntity<Object>> recibir(@RequestHeader(value = "X-RII-Key", required = false) String clave,
                                                @RequestHeader(value = "X-Sim-Forzar", required = false) String forzar,
                                                @RequestBody OrdenRequest orden) {
        if (!p.apiKey().equals(clave)) {
            return Mono.just(ResponseEntity.status(HttpStatus.UNAUTHORIZED).build());
        }
        if (orden.referencia() == null || orden.referencia().length() != 20 || orden.monto() == null
                || orden.monto() <= 0 || orden.cuentaDestino() == null || orden.bancoDestino() == null
                || orden.documentoBeneficiario() == null) {
            return Mono.just(ResponseEntity.badRequest().body((Object) Map.of("error", "orden inválida")));
        }
        ThreadLocalRandom azar = ThreadLocalRandom.current();
        if ("503".equals(forzar) || azar.nextDouble() < p.probabilidad503()) {
            return Mono.just(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build());
        }

        String estado = "ACEPTADA";
        String motivo = null;
        if (orden.cuentaDestino().startsWith("999")) {
            estado = "RECHAZADA";
            motivo = "CUENTA_DESTINO_INEXISTENTE";
        } else if ("RECHAZO".equals(forzar) || azar.nextDouble() < p.probabilidadRechazo()) {
            estado = "RECHAZADA";
            motivo = "CUENTA_DESTINO_INACTIVA";
        }
        RegistroOrdenes.ResultadoRegistro r = registro.registrar(orden.referencia(), estado, motivo);
        HttpStatus codigo = r.duplicada() ? HttpStatus.CONFLICT : HttpStatus.OK;
        OrdenResponse cuerpo = new OrdenResponse(r.orden().referencia(), r.orden().estado(), r.orden().motivo());
        log.info("orden ref={} estado={} duplicada={}", orden.referencia(), cuerpo.estado(), r.duplicada());

        return Mono.delay(latencia(forzar))
                .thenReturn(ResponseEntity.status(codigo).body((Object) cuerpo));
    }

    @GetMapping("/{referencia}")
    public Mono<ResponseEntity<OrdenResponse>> consultar(
            @RequestHeader(value = "X-RII-Key", required = false) String clave, @PathVariable String referencia) {
        if (!p.apiKey().equals(clave)) {
            return Mono.just(ResponseEntity.status(HttpStatus.UNAUTHORIZED).build());
        }
        ResponseEntity<OrdenResponse> respuesta = registro.consultar(referencia)
                .map(o -> ResponseEntity.ok(new OrdenResponse(o.referencia(), o.estado(), o.motivo())))
                .orElseGet(() -> ResponseEntity.notFound().build());
        return Mono.delay(latencia(null)).thenReturn(respuesta);
    }

    Duration latencia(String forzar) {
        ThreadLocalRandom azar = ThreadLocalRandom.current();
        if ("TIMEOUT".equals(forzar) || azar.nextDouble() < p.probabilidadColgar()) {
            return Duration.ofMillis(p.maxMs());
        }
        if ("LENTO".equals(forzar)) {
            return Duration.ofMillis(p.p99Ms());
        }
        if ("FIJA".equalsIgnoreCase(p.modoLatencia())) {
            return Duration.ofMillis(p.p50Ms());
        }
        double sigma = Math.log((double) p.p99Ms() / p.p50Ms()) / 2.3263;
        long ms = Math.round(p.p50Ms() * Math.exp(sigma * azar.nextGaussian()));
        return Duration.ofMillis(Math.min(ms, p.maxMs()));
    }
}
