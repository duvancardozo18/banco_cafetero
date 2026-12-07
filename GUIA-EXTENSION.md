# Guía de extensión: listar las transferencias de una cuenta en un rango de fechas

Pasos para agregar este endpoint:

```
GET /v1/cuentas/{numero}/transferencias?desde=2026-11-01&hasta=2026-11-30&limite=50
X-Documento-Cliente: CC 1094901222
```

Respuesta `200`: arreglo de transferencias (mismo formato que `GET /v1/transferencias/{id}`), de la más reciente a la más antigua. `403` si la cuenta no es del cliente. `400` si el rango es inválido.

Tiempo estimado: 1 a 2 horas.

---

## 0. Antes de empezar

El código tiene tres capas:

- `domain/`: reglas de negocio en Java puro.
- `application/`: casos de uso y puertos (interfaces), sin Spring.
- `infrastructure/`: REST, SQL, cliente de la RII y configuración.

Las dependencias van hacia adentro y `ArquitecturaTest` lo verifica. Una petición GET pasa por: controlador → caso de uso → repositorio → SQL.

Reglas de este endpoint:

- **Fechas en hora de Colombia** (UTC-5); la base guarda UTC. Por eso `T-05` (`2026-11-30T03:50:00Z`) es del 29 de noviembre.
- **Solo el titular** ve sus transferencias; en otro caso, `403`.
- **Use el índice** `ix_transferencia_origen_creada` con un rango directo sobre `creada_utc`. No aplique funciones a la columna (`DATE(creada_utc)`, `AT TIME ZONE`): eso causó el incidente del 30 de octubre.
- **Con límites:** máximo 31 días y 100 filas.

---

## 1. Dominio: un value object para el rango

Crea `domain/valor/RangoFechas.java`. Se valida al construirse.

```java
package co.bancocafetero.transferencias.domain.valor;

import co.bancocafetero.transferencias.domain.excepcion.SolicitudInvalidaException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/** Rango de días calendario (en la zona del banco), ambos extremos incluidos. Máximo 31 días. */
public record RangoFechas(LocalDate desde, LocalDate hasta) {

    public static final int MAX_DIAS = 31;

    public RangoFechas {
        if (desde == null || hasta == null || hasta.isBefore(desde)) {
            throw new SolicitudInvalidaException("Rango de fechas inválido");
        }
        if (ChronoUnit.DAYS.between(desde, hasta) >= MAX_DIAS) {
            throw new SolicitudInvalidaException("El rango no puede superar 31 días");
        }
    }

    /** Primer instante UTC del día "desde" en la zona del banco (incluido). */
    public Instant inicioUtc(ZoneId zona) {
        return desde.atStartOfDay(zona).toInstant();
    }

    /** Primer instante UTC del día siguiente a "hasta" (excluido). */
    public Instant finExclusivoUtc(ZoneId zona) {
        return hasta.plusDays(1).atStartOfDay(zona).toInstant();
    }
}
```

Prueba (`src/test/java/.../domain/valor/RangoFechasTest.java`):

```java
@Test
void convierteDiasColombiaAInstantesUtc() {
    RangoFechas r = new RangoFechas(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 11, 30));
    ZoneId bogota = ZoneId.of("America/Bogota");
    assertThat(r.inicioUtc(bogota)).isEqualTo(Instant.parse("2026-11-30T05:00:00Z"));
    assertThat(r.finExclusivoUtc(bogota)).isEqualTo(Instant.parse("2026-12-01T05:00:00Z"));
}

@Test
void rechazaRangosInvertidosOMayoresA31Dias() {
    assertThatThrownBy(() -> new RangoFechas(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 11, 1)))
            .isInstanceOf(SolicitudInvalidaException.class);
    assertThatThrownBy(() -> new RangoFechas(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 11, 30)))
            .isInstanceOf(SolicitudInvalidaException.class);
}
```

## 2. Puerto: un método nuevo en el repositorio

En `application/puerto/TransferenciaRepositorio.java` agrega:

```java
/** Transferencias de la cuenta con creada_utc en [desde, hastaExclusivo), de la más reciente a la más antigua. */
Flux<Transferencia> listarPorCuenta(NumeroCuenta cuenta, Instant desde, Instant hastaExclusivo, int limite);
```

(importa `co.bancocafetero.transferencias.domain.valor.NumeroCuenta`).

El código no compilará hasta completar los pasos 3 y 4. Es lo esperado.

## 3. Adaptador: el SQL

En `infrastructure/persistencia/TransferenciaR2dbcAdaptador.java`:

```java
@Override
public Flux<Transferencia> listarPorCuenta(NumeroCuenta cuenta, Instant desde, Instant hastaExclusivo, int limite) {
    return db.sql("SELECT " + COLUMNAS + """
                     FROM transferencia
                    WHERE cuenta_origen = :cuenta
                      AND creada_utc >= :desde
                      AND creada_utc < :hasta
                    ORDER BY creada_utc DESC
                    LIMIT :limite""")
            .bind("cuenta", cuenta.valor())
            .bind("desde", desde)
            .bind("hasta", hastaExclusivo)
            .bind("limite", limite)
            .map((row, meta) -> mapear(row))
            .all();
}
```

Verifica el plan en tu base local (`docker compose up`, luego `psql -h localhost -U transferencias`):

```sql
EXPLAIN SELECT id FROM transferencia
WHERE cuenta_origen = '0012-3456-7803'
  AND creada_utc >= '2026-11-30T05:00:00Z' AND creada_utc < '2026-12-01T05:00:00Z'
ORDER BY creada_utc DESC LIMIT 50;
```

Debe decir `Index Scan using ix_transferencia_origen_creada`. Con pocos datos puede salir `Seq Scan`; cargue más con `perf/cargar-historia-nomina.sql`.

## 4. Fake de pruebas

En `src/test/java/.../application/fakes/TransferenciasEnMemoria.java`:

```java
@Override
public synchronized Flux<Transferencia> listarPorCuenta(NumeroCuenta cuenta, Instant desde, Instant hastaExclusivo,
                                                        int limite) {
    return Flux.fromIterable(transferencias.values().stream()
            .filter(t -> t.cuentaOrigen().equals(cuenta))
            .filter(t -> !t.creada().isBefore(desde) && t.creada().isBefore(hastaExclusivo))
            .sorted(Comparator.comparing(Transferencia::creada).reversed())
            .limit(limite)
            .toList());
}
```

## 5. Caso de uso

Crea `application/casouso/ListarTransferenciasUseCase.java`. Sigue el patrón de `ConsultarSaldoUseCase`:

```java
package co.bancocafetero.transferencias.application.casouso;

import co.bancocafetero.transferencias.application.puerto.CuentaRepositorio;
import co.bancocafetero.transferencias.application.puerto.TransferenciaRepositorio;
import co.bancocafetero.transferencias.domain.excepcion.AccesoDenegadoException;
import co.bancocafetero.transferencias.domain.modelo.ReglasTransferencia;
import co.bancocafetero.transferencias.domain.modelo.Transferencia;
import co.bancocafetero.transferencias.domain.valor.Documento;
import co.bancocafetero.transferencias.domain.valor.NumeroCuenta;
import co.bancocafetero.transferencias.domain.valor.RangoFechas;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.ZoneId;

/** GET /v1/cuentas/{numero}/transferencias. */
public class ListarTransferenciasUseCase {

    public static final int LIMITE_MAXIMO = 100;

    private final CuentaRepositorio cuentas;
    private final TransferenciaRepositorio transferencias;
    private final ReglasTransferencia reglas;

    public ListarTransferenciasUseCase(CuentaRepositorio cuentas, TransferenciaRepositorio transferencias,
                                       ReglasTransferencia reglas) {
        this.cuentas = cuentas;
        this.transferencias = transferencias;
        this.reglas = reglas;
    }

    public Flux<Transferencia> ejecutar(NumeroCuenta numero, Documento cliente, RangoFechas rango, int limite) {
        int limiteEfectivo = Math.min(Math.max(limite, 1), LIMITE_MAXIMO);
        ZoneId zona = reglas.zonaHoraria();
        return cuentas.buscar(numero)
                .filter(cuenta -> cuenta.perteneceA(cliente))
                .switchIfEmpty(Mono.error(AccesoDenegadoException::new))
                .flatMapMany(cuenta -> transferencias.listarPorCuenta(
                        numero, rango.inicioUtc(zona), rango.finExclusivoUtc(zona), limiteEfectivo));
    }
}
```

## 6. Registrar el caso de uso

En `infrastructure/configuracion/CasosDeUsoConfig.java`:

```java
@Bean
public ListarTransferenciasUseCase listarTransferenciasUseCase(CuentaRepositorio cuentas,
                                                               TransferenciaRepositorio transferencias,
                                                               ReglasTransferencia reglas) {
    return new ListarTransferenciasUseCase(cuentas, transferencias, reglas);
}
```

No use `@Service`: la capa de aplicación no usa Spring.

## 7. Controlador

En `infrastructure/entrada/rest/CuentaController.java`, agrega el caso de uso al constructor y este método:

```java
@GetMapping("/{numero}/transferencias")
public Flux<TransferenciaResponse> transferencias(
        @RequestHeader(Encabezados.DOCUMENTO_CLIENTE) String documentoCliente,
        @PathVariable String numero,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
        @RequestParam(defaultValue = "50") int limite) {
    return Mono.fromCallable(() -> Documento.de(documentoCliente))
            .flatMapMany(cliente -> listar.ejecutar(NumeroCuenta.de(numero), cliente, new RangoFechas(desde, hasta), limite))
            .map(TransferenciaResponse::de);
}
```

- Los errores `400` y `403` ya los maneja `ManejadorErrores`.
- Cree `RangoFechas` dentro del `flatMapMany` para que su error viaje por el flujo.

## 8. Pruebas

**Caso de uso** (`ListarTransferenciasUseCaseTest`), con los datos de la sección 4.1. En `Escenario` agrega:

```java
public final ListarTransferenciasUseCase listar = new ListarTransferenciasUseCase(cuentas, transferencias, reglas);
```

```java
@Test
void listaElDiaColombiaDeLaMasRecienteALaMasAntigua() {
    Escenario e = new Escenario();
    RangoFechas dia30 = new RangoFechas(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 11, 30));

    List<Transferencia> r = e.listar.ejecutar(NumeroCuenta.de("0012-3456-7803"), Documento.de("CC 1094901222"),
            dia30, 50).collectList().block();

    // T-05 (03:50 UTC) es del 29 en Colombia: no aparece.
    assertThat(r).extracting(Transferencia::id).containsExactly("T-04", "T-03", "T-02", "T-01");
}

@Test
void cuentaAjenaEsAccesoDenegado() {
    Escenario e = new Escenario();
    RangoFechas dia30 = new RangoFechas(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 11, 30));
    StepVerifier.create(e.listar.ejecutar(NumeroCuenta.de("0012-3456-7803"), Documento.de("CC 41923554"), dia30, 50))
            .expectError(AccesoDenegadoException.class)
            .verify();
}

@Test
void respetaElLimite() {
    Escenario e = new Escenario();
    RangoFechas dia30 = new RangoFechas(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 11, 30));
    assertThat(e.listar.ejecutar(NumeroCuenta.de("0012-3456-7803"), Documento.de("CC 1094901222"), dia30, 2)
            .collectList().block()).extracting(Transferencia::id).containsExactly("T-04", "T-03");
}
```

**Controlador**: `TransferenciaControllerTest` carga también `CuentaController`. Como ahora `CuentaController` necesita `ListarTransferenciasUseCase`, **agrega** en esa clase:

```java
@MockitoBean
private ListarTransferenciasUseCase listar;
```

y una prueba de `200` con el arreglo y de `400` con `desde` posterior a `hasta`.

**Arquitectura**: si `ArquitecturaTest` falla, revise que no haya Spring en `application` ni en `domain`.

## 9. Probarlo a mano

```bash
docker compose up --build -d
curl -s "http://localhost:8080/v1/cuentas/0012-3456-7803/transferencias?desde=2026-11-30&hasta=2026-11-30" \
     -H "X-Documento-Cliente: CC 1094901222"
```

Debe devolver T-04, T-03, T-02 y T-01.

## 10. Lista de chequeo antes del pull request

- [ ] `mvn verify` pasa (incluye `ArquitecturaTest`).
- [ ] La consulta usa un rango sobre `creada_utc`, sin funciones sobre la columna, y tiene `LIMIT`.
- [ ] Las fechas se convierten con la zona de `ReglasTransferencia` (nunca `ZoneId.systemDefault()`).
- [ ] Ningún log ni mensaje de error incluye números completos de cuenta o documento (usa los value objects: su `toString()` ya enmascara).
- [ ] El endpoint está documentado en `README.md` y la decisión (límite, rango máximo, 403) en `DECISIONES.md`.

## Siguientes pasos posibles (no incluidos)

- Paginación por cursor (`antesDe=<fecha de la última fila>`). Evite `OFFSET`.
- Filtro por estado (`?estado=EXITOSA`).
