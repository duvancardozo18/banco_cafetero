package co.bancocafetero.transferencias.application.casouso;

import co.bancocafetero.transferencias.application.dto.SolicitudTransferencia;
import co.bancocafetero.transferencias.application.fakes.Escenario;
import co.bancocafetero.transferencias.application.puerto.RedInterbancariaNoDisponibleException;
import co.bancocafetero.transferencias.domain.excepcion.AccesoDenegadoException;
import co.bancocafetero.transferencias.domain.excepcion.CodigoRechazo;
import co.bancocafetero.transferencias.domain.excepcion.ConflictoIdempotenciaException;
import co.bancocafetero.transferencias.domain.excepcion.RechazoTransferenciaException;
import co.bancocafetero.transferencias.domain.modelo.EstadoTransferencia;
import co.bancocafetero.transferencias.domain.modelo.RespuestaRii;
import co.bancocafetero.transferencias.domain.modelo.Transferencia;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RealizarTransferenciaUseCaseTest {

    private final Escenario e = new Escenario();

    private Transferencia ejecutar(SolicitudTransferencia s) {
        return e.realizar.ejecutar(s).block();
    }

    private void esperarRechazo(SolicitudTransferencia s, CodigoRechazo codigo) {
        StepVerifier.create(e.realizar.ejecutar(s))
                .expectErrorSatisfies(err -> assertThat(err)
                        .isInstanceOf(RechazoTransferenciaException.class)
                        .extracting(x -> ((RechazoTransferenciaException) x).codigo())
                        .isEqualTo(codigo))
                .verify();
    }

    @Nested
    @DisplayName("Casos pedidos en la sección 5.1")
    class CasosDelEnunciado {

        @Test
        @DisplayName("1.000.000 desde 7801 (exenta): GMF solo sobre lo que supera el cupo de 350 UVT")
        void desde7801CobraGmfSoloSobreElExcedenteDelCupoExento() {
            Transferencia t = ejecutar(e.solicitud("CC 1094887123", "0012-3456-7801", "B-01", 1_000_000));

            assertThat(t.estado()).isEqualTo(EstadoTransferencia.EXITOSA);
            assertThat(t.gmf().valor()).isEqualTo(2_276);
            assertThat(t.totalDebitado().valor()).isEqualTo(1_002_276);
            assertThat(e.saldo("0012-3456-7801")).isEqualTo(5_000_000 - 1_002_276);
            assertThat(e.cuentas.obtener("0012-3456-7801").cupoExentoRestante(YearMonth.of(2026, 11), e.reglas).valor())
                    .isZero();
            assertThat(e.transferidoHoy("0012-3456-7801")).isEqualTo(1_800_000 + 1_000_000);
        }

        @Test
        @DisplayName("1.000.000 desde 7805: el saldo cubre el monto pero no monto + GMF -> SALDO_INSUFICIENTE")
        void desde7805SaldoInsuficientePorElGmf() {
            esperarRechazo(e.solicitud("CC 24578001", "0012-3456-7805", "B-04", 1_000_000),
                    CodigoRechazo.SALDO_INSUFICIENTE);

            assertThat(e.saldo("0012-3456-7805")).isEqualTo(1_003_000);
            assertThat(e.rii.enviadas).isEmpty();
        }

        @Test
        @DisplayName("1.500.000 desde 7803: completa exactamente el tope (T-05 es del 29 en Colombia y T-04 fue rechazada)")
        void desde7803UnMillonQuinientosLlegaExactoAlTope() {
            assertThat(e.transferidoHoy("0012-3456-7803")).isEqualTo(18_500_000);

            Transferencia t = ejecutar(e.solicitud("CC 1094901222", "0012-3456-7803", "B-02", 1_500_000));

            assertThat(t.estado()).isEqualTo(EstadoTransferencia.EXITOSA);
            assertThat(t.gmf().valor()).isEqualTo(6_000);
            assertThat(e.saldo("0012-3456-7803")).isEqualTo(30_000_000 - 1_506_000);
            assertThat(e.transferidoHoy("0012-3456-7803")).isEqualTo(20_000_000);
        }

        @Test
        @DisplayName("2.000.000 desde 7803: 18.500.000 + 2.000.000 supera 20.000.000 -> TOPE_DIARIO_EXCEDIDO")
        void desde7803DosMillonesExcedeElTope() {
            esperarRechazo(e.solicitud("CC 1094901222", "0012-3456-7803", "B-02", 2_000_000),
                    CodigoRechazo.TOPE_DIARIO_EXCEDIDO);

            assertThat(e.saldo("0012-3456-7803")).isEqualTo(30_000_000);
            assertThat(e.transferidoHoy("0012-3456-7803")).isEqualTo(18_500_000);
        }
    }

    @Nested
    class ReglasDeNegocio {

        @Test
        void cuentaBloqueadaEsRechazada() {
            esperarRechazo(e.solicitud("CC 1097333444", "0012-3456-7806", "B-01", 10_000), CodigoRechazo.CUENTA_NO_ACTIVA);
        }

        @Test
        void beneficiarioInscritoParaOtraCuentaEsRechazado() {
            esperarRechazo(e.solicitud("CC 1094887123", "0012-3456-7801", "B-02", 10_000),
                    CodigoRechazo.BENEFICIARIO_NO_INSCRITO);
        }

        @Test
        void beneficiarioInexistenteEsRechazado() {
            esperarRechazo(e.solicitud("CC 1094887123", "0012-3456-7801", "B-99", 10_000),
                    CodigoRechazo.BENEFICIARIO_NO_INSCRITO);
        }

        @ParameterizedTest
        @ValueSource(strings = {"999", "0", "-1000", "20000001", "1000.5", "15000.01"})
        void montoFueraDeRangoONoEnteroEsInvalido(String monto) {
            esperarRechazo(e.solicitud("CC 1094887123", "0012-3456-7801", "B-01", new BigDecimal(monto), UUID.randomUUID()),
                    CodigoRechazo.MONTO_INVALIDO);
        }

        @Test
        void montoMinimoEsValido() {
            Transferencia t = ejecutar(e.solicitud("NIT 901234567", "0012-3456-7804", "B-03", 1_000));
            assertThat(t.estado()).isEqualTo(EstadoTransferencia.EXITOSA);
            assertThat(t.gmf().valor()).isEqualTo(4);
        }

        @Test
        void montoMaximoEsValidoComoMontoPeroPasaPorElTope() {
            esperarRechazo(e.solicitud("NIT 901234567", "0012-3456-7804", "B-03", 20_000_000),
                    CodigoRechazo.TOPE_DIARIO_EXCEDIDO);
        }

        @Test
        void elDiaSeCuentaEnHoraColombia() {
            e.reloj.fijar(java.time.Instant.parse("2026-12-01T04:30:00Z"));
            esperarRechazo(e.solicitud("CC 1094901222", "0012-3456-7803", "B-02", 2_000_000),
                    CodigoRechazo.TOPE_DIARIO_EXCEDIDO);

            e.reloj.fijar(java.time.Instant.parse("2026-12-01T05:30:00Z"));
            assertThat(ejecutar(e.solicitud("CC 1094901222", "0012-3456-7803", "B-02", 2_000_000)).estado())
                    .isEqualTo(EstadoTransferencia.EXITOSA);
        }

        @Test
        void saldoJustoParaMontoMasGmfEsAceptado() {
            Transferencia t = ejecutar(e.solicitud("CC 24578001", "0012-3456-7805", "B-04", 999_000));
            assertThat(t.totalDebitado().valor()).isEqualTo(1_002_996);
            assertThat(e.saldo("0012-3456-7805")).isEqualTo(4);
        }
    }

    @Nested
    class Seguridad {

        @Test
        void cuentaDeOtroClienteResponde403() {
            StepVerifier.create(e.realizar.ejecutar(e.solicitud("CC 41923554", "0012-3456-7801", "B-01", 10_000)))
                    .expectError(AccesoDenegadoException.class)
                    .verify();
            assertThat(e.saldo("0012-3456-7801")).isEqualTo(5_000_000);
        }

        @Test
        void cuentaInexistenteTambienResponde403ParaNoRevelarCualesExisten() {
            StepVerifier.create(e.realizar.ejecutar(e.solicitud("CC 41923554", "0012-3456-9999", "B-01", 10_000)))
                    .expectError(AccesoDenegadoException.class)
                    .verify();
        }

        @Test
        void laPropiedadSeValidaAntesQueElEstadoDeLaCuenta() {
            StepVerifier.create(e.realizar.ejecutar(e.solicitud("CC 41923554", "0012-3456-7806", "B-01", 10_000)))
                    .expectError(AccesoDenegadoException.class)
                    .verify();
        }
    }

    @Nested
    class Idempotencia {

        @Test
        void reintentoConLaMismaClaveNoDebitaNiEnviaOtraVez() {
            SolicitudTransferencia s = e.solicitud("NIT 901234567", "0012-3456-7804", "B-03", 1_000_000);

            Transferencia primera = ejecutar(s);
            Transferencia reintento = ejecutar(s);

            assertThat(reintento.id()).isEqualTo(primera.id());
            assertThat(e.rii.enviadas).hasSize(1);
            assertThat(e.saldo("0012-3456-7804")).isEqualTo(250_000_000 - 1_004_000);
            assertThat(e.transferidoHoy("0012-3456-7804")).isEqualTo(16_000_000);
        }

        @Test
        void reintentoMientrasSigueEnVerificacionDevuelveElEstadoActualSinReenviar() {
            e.rii.responderEnvio(new RespuestaRii.SinRespuesta("timeout"));
            SolicitudTransferencia s = e.solicitud("NIT 901234567", "0012-3456-7804", "B-03", 1_000_000);

            assertThat(ejecutar(s).estado()).isEqualTo(EstadoTransferencia.EN_VERIFICACION);
            assertThat(ejecutar(s).estado()).isEqualTo(EstadoTransferencia.EN_VERIFICACION);
            assertThat(e.rii.enviadas).hasSize(1);
        }

        @Test
        void mismaClaveConOtroCuerpoEsConflicto() {
            UUID clave = UUID.randomUUID();
            ejecutar(e.solicitud("NIT 901234567", "0012-3456-7804", "B-03", BigDecimal.valueOf(1_000_000), clave));

            StepVerifier.create(e.realizar.ejecutar(
                            e.solicitud("NIT 901234567", "0012-3456-7804", "B-03", BigDecimal.valueOf(2_000_000), clave)))
                    .expectError(ConflictoIdempotenciaException.class)
                    .verify();
            assertThat(e.rii.enviadas).hasSize(1);
        }

        @Test
        void carreraEntreInstanciasConLaMismaClave_laBaseDecideYNoHayDobleDebito() {
            SolicitudTransferencia s = e.solicitud("NIT 901234567", "0012-3456-7804", "B-03", 1_000_000);
            Transferencia primera = ejecutar(s);

            e.transferencias.ocultarProximaBusquedaPorIdempotencia = true;
            Transferencia segunda = ejecutar(s);

            assertThat(segunda.id()).isEqualTo(primera.id());
            assertThat(e.transacciones.revertidas).isEqualTo(1);
            assertThat(e.saldo("0012-3456-7804")).isEqualTo(250_000_000 - 1_004_000);
            assertThat(e.rii.enviadas).hasSize(1);
        }
    }

    @Nested
    class RespuestasDeLaRii {

        @Test
        void sinRespuestaQuedaEnVerificacionConLosFondosReservados() {
            e.rii.responderEnvio(new RespuestaRii.SinRespuesta("timeout"));

            Transferencia t = ejecutar(e.solicitud("NIT 901234567", "0012-3456-7804", "B-03", 1_000_000));

            assertThat(t.estado()).isEqualTo(EstadoTransferencia.EN_VERIFICACION);
            assertThat(t.proximaVerificacion()).isEqualTo(Escenario.AHORA.plusSeconds(5));
            assertThat(e.saldo("0012-3456-7804")).isEqualTo(250_000_000 - 1_004_000);
        }

        @Test
        void rechazoDeLaRiiRevierteDebitoTopeYCupoExento() {
            e.rii.responderEnvio(new RespuestaRii.Rechazada("CUENTA_DESTINO_INACTIVA"));

            Transferencia t = ejecutar(e.solicitud("CC 1094887123", "0012-3456-7801", "B-01", 1_000_000));

            assertThat(t.estado()).isEqualTo(EstadoTransferencia.RECHAZADA);
            assertThat(t.motivoRechazo()).isEqualTo("CUENTA_DESTINO_INACTIVA");
            assertThat(e.saldo("0012-3456-7801")).isEqualTo(5_000_000);
            assertThat(e.transferidoHoy("0012-3456-7801")).isEqualTo(1_800_000);
            assertThat(e.cuentas.obtener("0012-3456-7801").acumuladoExentoMes().valor()).isEqualTo(17_900_000);
        }

        @Test
        void conLaRiiCaidaNoSeDebitaYSeResponde503() {
            e.rii.disponible = false;

            StepVerifier.create(e.realizar.ejecutar(e.solicitud("NIT 901234567", "0012-3456-7804", "B-03", 1_000_000)))
                    .expectError(RedInterbancariaNoDisponibleException.class)
                    .verify();
            assertThat(e.saldo("0012-3456-7804")).isEqualTo(250_000_000);
            assertThat(e.transferencias.todas()).hasSize(10);
        }

        @Test
        void laOrdenLlevaLaReferenciaYLosDatosDelBeneficiario() {
            Transferencia t = ejecutar(e.solicitud("CC 24578001", "0012-3456-7805", "B-04", 500_000));

            assertThat(e.rii.enviadas).singleElement().satisfies(orden -> {
                assertThat(orden.referencia()).isEqualTo(t.referenciaRii());
                assertThat(orden.referencia().valor()).hasSize(20).startsWith("BCS20261130");
                assertThat(orden.destino().banco()).isEqualTo("1013");
                assertThat(orden.destino().numero()).isEqualTo("33300445566");
                assertThat(orden.documentoBeneficiario().valor()).isEqualTo("CC 1088777666");
                assertThat(orden.monto().valor()).isEqualTo(500_000);
            });
        }
    }
}
