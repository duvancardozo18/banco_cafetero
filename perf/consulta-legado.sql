SELECT COALESCE(SUM(monto), 0) FROM transferencia_legado
WHERE cuenta_origen = '0012-3456-7804' AND estado <> 'RECHAZADA'
  AND (creada_utc AT TIME ZONE 'America/Bogota')::date = DATE '2026-10-30';
