SELECT numero, titular_documento, tipo, estado, saldo_disponible, exenta_gmf, acumulado_exento_mes, mes_acumulado
  FROM cuenta WHERE numero = '0012-3456-7804';
SELECT monto_total FROM acumulado_diario
  WHERE cuenta_origen = '0012-3456-7804' AND fecha = (now() AT TIME ZONE 'America/Bogota')::date;
