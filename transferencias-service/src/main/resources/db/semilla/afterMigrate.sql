INSERT INTO cuenta (numero, titular_documento, tipo, estado, saldo_disponible, exenta_gmf, acumulado_exento_mes, mes_acumulado) VALUES
    ('0012-3456-7801', 'CC 1094887123', 'AHORROS',   'ACTIVA',      5000000, TRUE,  17900000, '2026-11'),
    ('0012-3456-7802', 'CC 41923554',   'AHORROS',   'ACTIVA',      2000000, FALSE,        0, '2026-11'),
    ('0012-3456-7803', 'CC 1094901222', 'CORRIENTE', 'ACTIVA',     30000000, FALSE,        0, '2026-11'),
    ('0012-3456-7804', 'NIT 901234567', 'CORRIENTE', 'ACTIVA',    250000000, FALSE,        0, '2026-11'),
    ('0012-3456-7805', 'CC 24578001',   'AHORROS',   'ACTIVA',      1003000, FALSE,        0, '2026-11'),
    ('0012-3456-7806', 'CC 1097333444', 'AHORROS',   'BLOQUEADA',    800000, TRUE,         0, '2026-11')
ON CONFLICT (numero) DO NOTHING;

INSERT INTO beneficiario (id, cuenta_origen, banco_destino, cuenta_destino, documento_beneficiario) VALUES
    ('B-01', '0012-3456-7801', '1007', '55501234567', 'CC 79555111'),
    ('B-02', '0012-3456-7803', '1051', '77700112233', 'CC 52888999'),
    ('B-03', '0012-3456-7804', '1007', '55509876543', 'NIT 900111222'),
    ('B-04', '0012-3456-7805', '1013', '33300445566', 'CC 1088777666')
ON CONFLICT (id) DO NOTHING;

INSERT INTO transferencia (id, cuenta_origen, beneficiario_id, documento_cliente, monto, gmf, estado, referencia_rii,
                           creada_utc, actualizada_utc, intentos_rii, ultimo_envio_rii, proxima_verificacion)
SELECT t.id, t.cuenta_origen, t.beneficiario_id, c.titular_documento, t.monto, t.gmf, t.estado,
       'BCS' || to_char(t.creada_utc AT TIME ZONE 'America/Bogota', 'YYYYMMDD') || lpad(t.n::text, 9, '0'),
       t.creada_utc, t.creada_utc, 1, t.creada_utc,
       CASE WHEN t.estado IN ('EN_PROCESO', 'EN_VERIFICACION') THEN t.creada_utc + INTERVAL '30 seconds' END
FROM (VALUES
    ('T-01',  1, '0012-3456-7803', 'B-02',  6000000, 24000, 'EXITOSA',         TIMESTAMPTZ '2026-11-30T13:05:00Z'),
    ('T-02',  2, '0012-3456-7803', 'B-02',  7500000, 30000, 'EXITOSA',         TIMESTAMPTZ '2026-11-30T14:20:00Z'),
    ('T-03',  3, '0012-3456-7803', 'B-02',  5000000, 20000, 'EN_VERIFICACION', TIMESTAMPTZ '2026-11-30T15:02:00Z'),
    ('T-04',  4, '0012-3456-7803', 'B-02',  5000000, 20000, 'RECHAZADA',       TIMESTAMPTZ '2026-11-30T15:40:00Z'),
    ('T-05',  5, '0012-3456-7803', 'B-02',  4000000, 16000, 'EXITOSA',         TIMESTAMPTZ '2026-11-30T03:50:00Z'),
    ('T-06',  6, '0012-3456-7801', 'B-01',  1500000,     0, 'EXITOSA',         TIMESTAMPTZ '2026-11-30T12:00:00Z'),
    ('T-07',  7, '0012-3456-7804', 'B-03', 12000000, 48000, 'EXITOSA',         TIMESTAMPTZ '2026-11-30T16:10:00Z'),
    ('T-08',  8, '0012-3456-7805', 'B-04',   200000,   800, 'EXITOSA',         TIMESTAMPTZ '2026-11-30T16:30:00Z'),
    ('T-09',  9, '0012-3456-7804', 'B-03',  3000000, 12000, 'EXITOSA',         TIMESTAMPTZ '2026-11-30T17:05:00Z'),
    ('T-10', 10, '0012-3456-7801', 'B-01',   300000,     0, 'EXITOSA',         TIMESTAMPTZ '2026-11-30T17:20:00Z')
) AS t (id, n, cuenta_origen, beneficiario_id, monto, gmf, estado, creada_utc)
JOIN cuenta c ON c.numero = t.cuenta_origen
ON CONFLICT (id) DO NOTHING;

INSERT INTO acumulado_diario (cuenta_origen, fecha, monto_total)
SELECT cuenta_origen, (creada_utc AT TIME ZONE 'America/Bogota')::date, SUM(monto)
FROM transferencia
WHERE estado <> 'RECHAZADA'
GROUP BY cuenta_origen, (creada_utc AT TIME ZONE 'America/Bogota')::date
ON CONFLICT (cuenta_origen, fecha) DO NOTHING;
