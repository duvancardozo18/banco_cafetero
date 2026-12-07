BEGIN;
SELECT numero, titular_documento, tipo, estado, saldo_disponible, exenta_gmf, acumulado_exento_mes, mes_acumulado
  FROM cuenta WHERE numero = '0012-3456-7804' FOR UPDATE;
SELECT id, cuenta_origen, banco_destino, cuenta_destino, documento_beneficiario FROM beneficiario WHERE id = 'B-03';
SELECT monto_total FROM acumulado_diario
  WHERE cuenta_origen = '0012-3456-7804' AND fecha = (now() AT TIME ZONE 'America/Bogota')::date;
SELECT nextval('seq_referencia_rii') AS n \gset
UPDATE cuenta SET saldo_disponible = saldo_disponible - 1004, acumulado_exento_mes = 0, mes_acumulado = '2026-12'
  WHERE numero = '0012-3456-7804';
INSERT INTO acumulado_diario (cuenta_origen, fecha, monto_total)
  VALUES ('0012-3456-7804', (now() AT TIME ZONE 'America/Bogota')::date, 1000)
  ON CONFLICT (cuenta_origen, fecha) DO UPDATE SET monto_total = acumulado_diario.monto_total + EXCLUDED.monto_total;
INSERT INTO transferencia (id, idempotency_key, hash_solicitud, documento_cliente, cuenta_origen, beneficiario_id,
                           monto, gmf, descripcion, estado, referencia_rii, motivo_rechazo, creada_utc,
                           actualizada_utc, intentos_rii, ultimo_envio_rii, proxima_verificacion)
  VALUES (gen_random_uuid()::text, gen_random_uuid(), 'h', 'NIT 901234567', '0012-3456-7804', 'B-03', 1000, 4,
          'carga', 'EN_PROCESO', 'BCS' || to_char(now(), 'YYYYMMDD') || lpad(:n::text, 9, '0'), NULL, now(), now(),
          1, now(), now() + interval '30 seconds');
COMMIT;
UPDATE transferencia SET estado = 'EXITOSA', motivo_rechazo = NULL, actualizada_utc = now(), intentos_rii = 1,
                         ultimo_envio_rii = now(), proxima_verificacion = NULL
  WHERE referencia_rii = 'BCS' || to_char(now(), 'YYYYMMDD') || lpad(:n::text, 9, '0') AND estado IN ('EN_PROCESO', 'EN_VERIFICACION');
