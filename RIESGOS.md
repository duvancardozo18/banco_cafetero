# Riesgos técnicos

Cada riesgo indica su probabilidad (en un año) y su impacto. Impacto alto significa que afecta dinero del cliente, cumplimiento o disponibilidad.

## R-01. La RII no responde por más de 5 minutos

Probabilidad media, impacto alto. Las órdenes enviadas no pueden cerrarse, porque solo la RII sabe si las aceptó.

- **Hoy:** el reconciliador reintenta, deja una alerta en el log a los 4 minutos y se dejan de aceptar transferencias nuevas.
- **Falta:** alarma sobre ese log, procedimiento con la RII y conciliación por archivo.

## R-02. Pago duplicado cerca de medianoche

Probabilidad baja, impacto alto. La referencia es única "por día"; si la RII no usa el día de Colombia, un reenvío podría duplicar el pago.

- **Hoy:** solo se reenvía el mismo día de Colombia; después solo se consulta.
- **Falta:** confirmar con la RII qué es un "día" y no reenviar desde las 23:55.

## R-03. Contador diario desalineado

Probabilidad baja, impacto medio. Una corrección manual o un error de código haría validar mal el tope.

- **Hoy:** el contador se actualiza en la misma transacción que el débito y el reverso.
- **Falta:** revisión nocturna contra la suma real.

## R-04. Cuenta con demasiado movimiento

Probabilidad baja, impacto medio. Los débitos de una misma cuenta se hacen uno por uno.

- **Hoy:** la transacción es muy corta (probada a 200/s sobre una sola cuenta).
- **Falta:** si se supera ese ritmo, procesar por lotes.

## R-05. Crecimiento de la tabla

Probabilidad alta, impacto medio. Son 180 millones de filas y unos 33 millones nuevas al año; el mantenimiento será cada vez más lento.

- **Hoy:** ninguna consulta del flujo recorre la historia.
- **Falta:** particionar por mes y archivar lo de más de 7 años.

## R-06. Datos personales en trazas de error

Probabilidad media, impacto alto. Los logs enmascaran el mensaje, pero no el stack trace.

- **Hoy:** el código propio solo registra la clase de la excepción.
- **Falta:** enmascarar también el stack trace y probarlo.

## R-07. Cambio mensual de la clave de la RII

Probabilidad media, impacto alto. Si la RII cambia la clave antes que el servicio, todo falla.

- **Hoy:** la clave se puede leer de un archivo que se relee cada 60 s.
- **Falta:** pedir un periodo con dos claves válidas y alertar los errores 401.

## R-08. UVT desactualizada

Probabilidad media, impacto medio. En enero se calcularía mal el GMF.

- **Hoy:** el valor está en la configuración (`transferencias.reglas.valor-uvt`).
- **Falta:** tabla de UVT por año con alerta.

## R-09. Cupo exento incompleto

Probabilidad media, impacto medio. Los retiros por otros canales no se suman aquí y el GMF podría cobrarse de menos.

- **Hoy:** se usa `acumulado_exento_mes` de la cuenta (supuesto S-08).
- **Falta:** que el core bancario entregue el acumulado del mes.

## R-10. Rechazos por lentitud pasajera de la RII

Probabilidad media, impacto medio. El circuit breaker podría rechazar transferencias que sí habrían salido.

- **Hoy:** el canal puede reintentar sin riesgo.
- **Falta:** ajustar los umbrales con datos de producción.

## R-11. Conexiones de base agotadas

Probabilidad baja, impacto alto. Puede ocurrir si la base se degrada por otra causa.

- **Hoy:** se espera máximo 1 s y se responde 503.
- **Falta:** alertas del pool y límite de concurrencia por cuenta.

## R-12. Código sin compilar ni ejecutar completo

Probabilidad alta, impacto medio. No había Docker ni acceso a Maven Central.

- **Hoy:** las pruebas están escritas.
- **Falta:** ejecutar `mvn verify`, `docker compose up` y k6.

## R-13. Desarrolladores nuevos en programación reactiva

Probabilidad media, impacto medio. Podrían bloquear el servicio o mezclar capas.

- **Hoy:** pruebas de arquitectura y guía de extensión.
- **Falta:** BlockHound para detectar bloqueos.

## R-14. Interbloqueos entre débito y reverso

Probabilidad baja, impacto medio.

- **Hoy:** ambos bloquean en el mismo orden: primero la cuenta.
- **Falta:** prueba de concurrencia.
