INSERT INTO transferencia (id, idempotency_key, hash_solicitud, documento_cliente, cuenta_origen, beneficiario_id,
                           monto, gmf, descripcion, estado, referencia_rii, motivo_rechazo, creada_utc,
                           actualizada_utc, intentos_rii, ultimo_envio_rii, proxima_verificacion)
SELECT 'H-' || g, NULL, NULL, 'NIT 901234567', '0012-3456-7804', 'B-03', 1000000, 4000, NULL, 'EXITOSA',
       'HIS' || lpad(g::text, 17, '0'), NULL,
       TIMESTAMPTZ '2026-11-29T17:00:00Z' - g * INTERVAL '113 seconds',
       TIMESTAMPTZ '2026-11-29T17:00:00Z' - g * INTERVAL '113 seconds', 1, NULL, NULL
FROM generate_series(1, 1941220) AS g;
ANALYZE transferencia;
