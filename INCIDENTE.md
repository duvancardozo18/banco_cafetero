# Incidente del 30 de octubre de 2026

## 1. Resumen

Durante el pago de nómina `NOMINA-1030` (cuenta `xxxx7804`), cada transferencia leía **toda la historia de la cuenta** (1,9 millones de filas) para validar el tope diario. La base llegó al 100 % de CPU, se agotaron las conexiones y fallaron las operaciones de todos los clientes. El canal reintentó y recibió `409`.

**Causa raíz:** el tope diario se calculaba sumando transferencias con un índice solo por cuenta (`idx_transferencia_origen`). El costo crecía con la historia de la cuenta.

## 2. Línea de tiempo

Horas UTC (Colombia es UTC-5).

- **16:58** Todo normal: p95 290 ms, CPU de la base 31 %.
- **17:00** Empieza el lote de nómina.
- **17:01** Primera consulta lenta (1,8 s) de la cuenta de nómina.
- **17:02** Se agotan las conexiones (30 de 30).
- **17:03** Fallan otras cuentas. El canal reintenta y recibe `409`. Un log expone cuenta y documento completos.
- **17:04** La consulta tarda 4,9 s y lee 1.941.220 filas. Se pasa de 3 a 6 instancias.
- **17:05** CPU al 100 %, p95 de casi 10 s.
- **17:06** Se pausa el lote (2.210 pendientes).
- **17:08** Todo se recupera.
- **17:15** Se reconcilian las 2 órdenes pendientes, 12 minutos después (el requisito es 5).
- **17:40** Se reanuda el lote y el problema vuelve en un minuto.

## 3. Hipótesis descartadas

- **La RII estaba lenta:** su p95 se mantuvo entre 400 y 520 ms. Sus 2 timeouts ocurrieron con la base ya saturada.
- **Demasiado tráfico:** el máximo fue 20,4 solicitudes/s, justo el requisito.
- **Memoria de la aplicación:** solo hubo una pausa de 410 ms.
- **Pocas conexiones:** al duplicarlas todo empeoró.
- **Toda la base estaba lenta:** la misma consulta tardó 38 ms en una cuenta normal.
- **Error de idempotencia:** el `409` empeoró la experiencia, pero fue consecuencia de la lentitud.

## 4. Causa raíz

La consulta era equivalente a:

```sql
SELECT SUM(monto) FROM transferencia
WHERE cuenta_origen = :cuenta AND estado <> 'RECHAZADA' AND <la fecha de creada es hoy>
```

El índice traía las filas de 7 años y la fecha se filtraba después. En una cuenta normal son pocas; en la de nómina, 1,9 millones.

1. El lote hacía muchas transferencias desde esa cuenta.
2. Las consultas pesadas saturaron la CPU.
3. Las conexiones quedaron ocupadas y todos tuvieron que esperar.
4. El POST superó los 10 s del canal, que reintentó.
5. Agregar instancias metió más consultas a una base ya saturada.

La prueba de que fue el lote: al pausarlo todo se normalizó, y al reanudarlo volvió el problema.

También influyeron:

- Los tiempos de espera sumaban más de 10 s (8 s de la RII y 5 s por conexión).
- El `409` a un reintento válido.
- La reconciliación tardó 12 minutos.
- El autoescalado no miraba la base, que era el cuello de botella.
- Un log con datos sensibles.

## 5. Reproducción medida

Con PostgreSQL 16 y los scripts de `perf/`:

- **Consulta anterior:** 418 ms. Con 10 clientes a la vez, 3,2 consultas/s y 3,1 s cada una.
- **Con índice por cuenta y fecha:** 0,24 ms.
- **Con contador diario (solución actual):** 0,04 ms y 45.816 consultas/s.

El lote necesitaba 10 consultas/s y la base solo atendía 3, por eso la cola crecía sin parar.

## 6. Cómo lo evita el servicio nuevo

- **Contador diario:** el tope se lee de una sola fila (`acumulado_diario`), sin importar la historia.
- **Índice por cuenta y fecha** para los demás listados.
- **La RII se llama fuera de la transacción:** no se retienen conexiones.
- **Tiempos cortos:** 1 s por conexión y 4 s para la RII. Sin conexión, responde 503.
- **Reintentos seguros:** devuelven el estado actual, sin `409` ni doble débito.
- **Reconciliador cada 5 s:** estado final en menos de 5 minutos si la RII responde.
- **Circuit breaker:** con la RII caída no se debita.
- **Logs enmascarados.**

El trabajo de base de un POST sobre la misma cuenta de nómina tarda ahora 7,4 ms (p95) a 20/s.

## 7. Lo que no se puede afirmar

- No se conoce el SQL exacto del sistema anterior; se dedujo de los logs.
- No hay métricas de bloqueos; pudieron sumar algo, pero no explican la CPU al 100 %.
- No se sabe cuántos clientes quedaron sin respuesta.
