package co.bancocafetero.transferencias.infrastructure.entrada.rest;

import co.bancocafetero.transferencias.application.casouso.ConsultarSaldoUseCase;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import co.bancocafetero.transferencias.infrastructure.entrada.rest.dto.SaldoResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/v1/cuentas")
public class CuentaController {

    private final ConsultarSaldoUseCase consultarSaldo;

    public CuentaController(ConsultarSaldoUseCase consultarSaldo) {
        this.consultarSaldo = consultarSaldo;
    }

    @GetMapping("/{numero}/saldo")
    public Mono<SaldoResponse> saldo(
            @RequestHeader(Encabezados.DOCUMENTO_CLIENTE) String documentoCliente,
            @PathVariable String numero) {
        return Mono.fromCallable(() -> Documento.de(documentoCliente))
                .flatMap(cliente -> consultarSaldo.ejecutar(NumeroCuenta.de(numero), cliente))
                .map(SaldoResponse::de);
    }
}
