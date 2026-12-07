package co.bancocafetero.transferencias.infrastructure.entrada.rest;

import co.bancocafetero.transferencias.application.casouso.ConsultarTransferenciaUseCase;
import co.bancocafetero.transferencias.application.casouso.RealizarTransferenciaUseCase;
import co.bancocafetero.transferencias.application.dto.SolicitudTransferencia;
import co.bancocafetero.transferencias.domain.modelo.Transferencia;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.IdempotencyKey;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import co.bancocafetero.transferencias.infrastructure.entrada.rest.dto.TransferenciaRequest;
import co.bancocafetero.transferencias.infrastructure.entrada.rest.dto.TransferenciaResponse;
import jakarta.validation.Valid;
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

@RestController
@RequestMapping("/v1/transferencias")
public class TransferenciaController {

    private final RealizarTransferenciaUseCase realizar;
    private final ConsultarTransferenciaUseCase consultar;

    public TransferenciaController(RealizarTransferenciaUseCase realizar, ConsultarTransferenciaUseCase consultar) {
        this.realizar = realizar;
        this.consultar = consultar;
    }

    @PostMapping
    public Mono<ResponseEntity<TransferenciaResponse>> crear(
            @RequestHeader(Encabezados.DOCUMENTO_CLIENTE) String documentoCliente,
            @RequestHeader(Encabezados.IDEMPOTENCY_KEY) String idempotencyKey,
            @Valid @RequestBody TransferenciaRequest cuerpo) {
        return Mono.fromCallable(() -> new SolicitudTransferencia(
                        Documento.de(documentoCliente),
                        IdempotencyKey.de(idempotencyKey),
                        NumeroCuenta.de(cuerpo.cuentaOrigen()),
                        cuerpo.beneficiarioId(),
                        cuerpo.monto(),
                        cuerpo.descripcion()))
                .flatMap(realizar::ejecutar)
                .map(t -> ResponseEntity.status(codigoHttp(t)).body(TransferenciaResponse.de(t)));
    }

    @GetMapping("/{id}")
    public Mono<TransferenciaResponse> obtener(
            @RequestHeader(Encabezados.DOCUMENTO_CLIENTE) String documentoCliente,
            @PathVariable String id) {
        return Mono.fromCallable(() -> Documento.de(documentoCliente))
                .flatMap(cliente -> consultar.ejecutar(id, cliente))
                .map(TransferenciaResponse::de);
    }

    static HttpStatus codigoHttp(Transferencia t) {
        return t.esFinal() ? HttpStatus.CREATED : HttpStatus.ACCEPTED;
    }
}
