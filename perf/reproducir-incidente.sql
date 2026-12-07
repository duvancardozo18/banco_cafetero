\timing on
DROP TABLE IF EXISTS transferencia_legado;
CREATE TABLE transferencia_legado (
    id            BIGSERIAL PRIMARY KEY,
    cuenta_origen VARCHAR(14) NOT NULL,
    monto         BIGINT      NOT NULL,
    estado        VARCHAR(16) NOT NULL,
    creada_utc    TIMESTAMPTZ NOT NULL
);

INSERT INTO transferencia_legado (cuenta_origen, monto, estado, creada_utc)
SELECT '0012-3456-7804', 1000000, CASE WHEN g % 50 = 0 THEN 'RECHAZADA' ELSE 'EXITOSA' END,
       TIMESTAMPTZ '2026-10-30T17:00:00Z' - (g * INTERVAL '113 seconds')
FROM generate_series(1, 1941220) AS g;

INSERT INTO transferencia_legado (cuenta_origen, monto, estado, creada_utc)
SELECT '0099-0000-' || lpad((g % 5000)::text, 4, '0'), 50000, 'EXITOSA',
       TIMESTAMPTZ '2026-10-30T17:00:00Z' - (g * INTERVAL '220 seconds')
FROM generate_series(1, 1000000) AS g;

CREATE INDEX idx_transferencia_origen ON transferencia_legado (cuenta_origen);
ANALYZE transferencia_legado;

\echo '=== A1) Consulta del monolito, plan elegido por el planificador en esta tabla de prueba ==='
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF)
SELECT COALESCE(SUM(monto), 0) FROM transferencia_legado
WHERE cuenta_origen = '0012-3456-7804' AND estado <> 'RECHAZADA'
  AND (creada_utc AT TIME ZONE 'America/Bogota')::date = DATE '2026-10-30';

SET enable_seqscan = off;
\echo '=== A2) Consulta del monolito con el plan del log (idx_transferencia_origen) ==='
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF)
SELECT COALESCE(SUM(monto), 0) FROM transferencia_legado
WHERE cuenta_origen = '0012-3456-7804' AND estado <> 'RECHAZADA'
  AND (creada_utc AT TIME ZONE 'America/Bogota')::date = DATE '2026-10-30';

RESET enable_seqscan;
\echo '=== B) Misma consulta con índice compuesto (cuenta_origen, creada_utc) y rango de fechas sargable ==='
CREATE INDEX ix_legado_origen_creada ON transferencia_legado (cuenta_origen, creada_utc);
ANALYZE transferencia_legado;
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF)
SELECT COALESCE(SUM(monto), 0) FROM transferencia_legado
WHERE cuenta_origen = '0012-3456-7804' AND estado <> 'RECHAZADA'
  AND creada_utc >= TIMESTAMPTZ '2026-10-30T05:00:00Z' AND creada_utc < TIMESTAMPTZ '2026-10-31T05:00:00Z';

\echo '=== C) Solución del servicio: contador acumulado_diario (una fila por cuenta y día) ==='
DROP TABLE IF EXISTS acumulado_diario_demo;
CREATE TABLE acumulado_diario_demo (cuenta_origen VARCHAR(14), fecha DATE, monto_total BIGINT, PRIMARY KEY (cuenta_origen, fecha));
INSERT INTO acumulado_diario_demo
SELECT cuenta_origen, (creada_utc AT TIME ZONE 'America/Bogota')::date, SUM(monto)
FROM transferencia_legado WHERE estado <> 'RECHAZADA' GROUP BY 1, 2;
ANALYZE acumulado_diario_demo;
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF)
SELECT monto_total FROM acumulado_diario_demo WHERE cuenta_origen = '0012-3456-7804' AND fecha = DATE '2026-10-30';
