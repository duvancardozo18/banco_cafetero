# Transferencias interbancarias — Banco Cafetero del Sur (DS-BE-20261119-m34t)

Servicio que recibe una transferencia, la valida, debita el monto más el GMF y la envía a la Red Interbancaria Inmediata (RII). No duplica débitos, reconcilia solo las órdenes sin respuesta y enmascara los datos sensibles. Reemplaza al monolito que falló el 30 de octubre.

Más detalle:

- [DECISIONES.md](DECISIONES.md): supuestos y decisiones.
- [INCIDENTE.md](INCIDENTE.md): qué pasó el 30 de octubre.
- [RIESGOS.md](RIESGOS.md): riesgos técnicos.
- [GUIA-EXTENSION.md](GUIA-EXTENSION.md): cómo agregar el listado de transferencias por fechas.

## Tecnologías

Java 21, Spring Boot 3.5 (WebFlux), PostgreSQL 16 con R2DBC, Flyway, Resilience4j, JUnit 5, Testcontainers, ArchUnit, Docker Compose y k6.

## Estructura

Arquitectura hexagonal: las dependencias van hacia adentro (infraestructura → aplicación → dominio) y `ArquitecturaTest` lo verifica.

```
transferencias-service/          el servicio
  src/main/java/co/bancocafetero/transferencias/
    domain/          reglas de negocio en Java puro
    application/     casos de uso y puertos
    infrastructure/  REST, base de datos, cliente RII, configuración
rii-simulator/       simulador local de la RII
perf/                pruebas de carga y mediciones
infra/nginx.conf     balanceador de las 2 instancias
```

## Cómo funciona una transferencia

1. **Idempotencia:** si el cliente ya envió esa `Idempotency-Key`, se devuelve la transferencia existente.
2. **Reserva:** en una transacción corta se bloquea la cuenta, se validan las reglas, se debita y se guarda como `EN_PROCESO`.
3. **Envío a la RII** (fuera de la transacción, máximo 4 s):
   - Aceptada: `EXITOSA`.
   - Rechazada: `RECHAZADA` y se devuelve el dinero.
   - Sin respuesta: `EN_VERIFICACION`.
4. **Reconciliador:** cada 5 s resuelve las pendientes. Toda transferencia llega a un estado final en menos de 5 minutos, siempre que la RII responda.

## Pruebas

Requiere Java 21 y Maven 3.9+:

```bash
mvn verify
```

Sin Maven: `docker compose --profile pruebas run --rm pruebas`.

Sin Docker, las pruebas contra PostgreSQL (`PersistenciaPostgresIT`) se saltan.

## Levantar el entorno

```bash
cp .env.example .env        # ponga sus propios valores
docker compose up --build
```

- API: `http://localhost:8080`
- Salud: `http://localhost:8080/actuator/health`
- Simulador RII: `http://localhost:8081`
- PostgreSQL: `localhost:5432` (base y usuario `transferencias`, clave en `.env`)

El perfil `local` carga datos de ejemplo. Al arrancar, el reconciliador rechaza la transferencia pendiente `T-03` y devuelve 5.020.000 a la cuenta 7803.

## Ejemplos

```bash
# Transferencia
curl -i -X POST http://localhost:8080/v1/transferencias \
  -H "Content-Type: application/json" \
  -H "X-Documento-Cliente: NIT 901234567" \
  -H "Idempotency-Key: $(uuidgen)" \
  -d '{"cuentaOrigen":"0012-3456-7804","beneficiarioId":"B-03","monto":1000000,"descripcion":"Nomina"}'

# Consultar una transferencia
curl -s http://localhost:8080/v1/transferencias/<id> -H "X-Documento-Cliente: NIT 901234567"

# Saldo
curl -s http://localhost:8080/v1/cuentas/0012-3456-7804/saldo -H "X-Documento-Cliente: NIT 901234567"
```

Códigos de respuesta:

- `201`: `EXITOSA`, o `RECHAZADA` por la RII.
- `202`: todavía sin estado final.
- `400`: encabezados o cuerpo mal formados.
- `403`: cuenta ajena o inexistente.
- `404`: transferencia ajena o inexistente.
- `409`: `Idempotency-Key` repetida con otro cuerpo.
- `422`: `CUENTA_NO_ACTIVA`, `BENEFICIARIO_NO_INSCRITO`, `MONTO_INVALIDO`, `SALDO_INSUFICIENTE` o `TOPE_DIARIO_EXCEDIDO`.
- `503`: RII caída o base saturada. Se puede reintentar con la misma clave.

## Configuración

Variables de entorno:

- `DB_R2DBC_URL`, `DB_JDBC_URL`, `DB_USUARIO`, `DB_CLAVE`: base de datos.
- `RII_URL`: dirección de la RII.
- `RII_API_KEY` o `RII_API_KEY_FILE`: clave de la RII. Con archivo se relee cada 60 s.
- `SPRING_PROFILES_ACTIVE=local`: carga los datos de ejemplo.

Las reglas de negocio y los tiempos están en `transferencias-service/src/main/resources/application.yml`.

### Simulador de la RII

Variables en `.env`:

- `SIMULADOR_MODO_LATENCIA`: `FIJA` (400 ms) o `LOGNORMAL` (p50 400 ms, p99 6 s, máximo 20 s).
- `SIMULADOR_PROB_RECHAZO`, `SIMULADOR_PROB_503`, `SIMULADOR_PROB_COLGAR`: probabilidad de cada falla.

Para forzar un caso, use el encabezado `X-Sim-Forzar` con `TIMEOUT`, `503`, `RECHAZO` o `LENTO`. Las cuentas destino que empiezan por `999` siempre se rechazan.

## Rendimiento

Requisitos: `POST /v1/transferencias` p95 ≤ 1.500 ms a 20 solicitudes/s, y consulta de saldo p95 ≤ 300 ms.

### Prueba completa (k6): pendiente de ejecutar

```bash
# En .env: SIMULADOR_MODO_LATENCIA=FIJA
docker compose up -d --build
docker compose --profile carga run --rm k6
```

Dura 2 minutos, usa una sola cuenta de nómina y falla si no se cumplen los requisitos. El resultado queda en `perf/resultado-k6.json`.

### Solo base de datos: medido

Con 1,9 millones de transferencias de historia en la cuenta (p95):

- POST a 20/s: **7,4 ms**.
- POST a 200/s: **10,1 ms**.
- Saldo a 10/s: **2,1 ms**.

Sumando los 400 ms de la RII, se estima un POST de unos 0,5 s. El dato definitivo es el de k6.

```bash
psql -d transferencias -f perf/cargar-historia-nomina.sql
pgbench -n -c 20 -j 2 -T 60 --rate=20 -l -f perf/pgbench-post-reserva.sql transferencias
pgbench -n -c 5  -j 1 -T 60 --rate=10 -l -f perf/pgbench-saldo.sql transferencias
```

## Estado de la verificación

- **Verificado:** el dominio (compilado con `javac`), el SQL en PostgreSQL 16 y el rendimiento de la base.
- **No ejecutado:** `mvn verify`, `docker compose up` ni k6, porque no había Docker ni acceso a Maven Central.
