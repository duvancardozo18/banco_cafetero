

## Supuestos

- **S-01.** `X-Documento-Cliente` llega como `TIPO NUMERO` (ej. `CC 1094887123`), igual que en los datos de ejemplo. Si no, se ajusta `Documento.de()`.
- **S-02.** Una cuenta origen inexistente responde `403`, para no revelar qué cuentas existen.
- **S-03.** Consultar la transferencia de otro cliente responde `404`.
- **S-04.** Si la RII rechaza, el POST responde `201` con estado `RECHAZADA`: la transferencia sí se creó.
- **S-05.** Un reintento mientras sigue `EN_PROCESO` responde `202`.
- **S-06.** La misma `Idempotency-Key` con otro cuerpo responde `409`.
- **S-07.** El tope diario usa el día de Colombia, suma montos sin GMF y no cuenta las rechazadas.
- **S-08.** `acumulado_exento_mes` es la fuente de verdad del cupo exento y se reinicia cada mes. Si otros canales lo consumen, habrá que leerlo del core (R-09).
- **S-09.** El GMF se redondea al peso más cercano; las mitades suben.
- **S-10.** El saldo disponible ya descuenta las reservas en curso.
- **S-11.** La RII define el "día" con la fecha de Colombia. Si es UTC, cambia la regla de reenvío (R-02).
- **S-12.** Las respuestas 200 y 409 de la RII traen `{referencia, estado, motivo}`.
- **S-13.** El documento del beneficiario se envía como `TIPO NUMERO`.
- **S-14.** Un rechazo `422` no se guarda: el reintento vuelve a evaluar las reglas.
- **S-15.** `1000.0` es un monto válido; `1000.5` o ausente es `MONTO_INVALIDO`.
- **S-16.** Con la RII caída se responde `503` sin debitar.
- **S-17.** Orden de validación: idempotencia, monto, propiedad, cuenta activa, beneficiario, tope y saldo.

## Decisiones
- Se utiliza Java 21 y Spring Boot 3.5 con WebFlux porque permite manejar operaciones no bloqueantes.
- Se implementa arquitectura limpia en un solo módulo para separar responsabilidades con menor configuración y controlar las dependencias mediante ArchUnit. Utilizando entidades inmutables para reducir errores de concurrencia y simplificar el código.

### **Datos y rendimiento**

- Se utiliza PostgreSQL con R2DBC y SQL manual para controlar y optimizar las consultas.
- Se utiliza Flyway para versionar los cambios de la base de datos.
- Se implementa un contador diario por cuenta para evitar consultas costosas.
- Se utiliza `FOR UPDATE` para evitar inconsistencias en operaciones simultáneas.
- Se configuran tiempos de espera para cumplir el límite de respuesta del canal.
- Se implementa un pool HTTP propio para controlar las conexiones con la RII.
- Se limita el pool de base de datos para evitar esperas excesivas.
- No se particiona la tabla porque el problema estaba en los índices y no en el volumen de datos.

### **Resiliencia e integración con la RII**

- Se llama a la RII fuera de la transacción para no mantener conexiones ocupadas.
- Se utiliza un índice único para evitar débitos duplicados.
- Se responde con `202` cuando una operación sigue en proceso.
- Se evitan reintentos inmediatos para no sobrecargar la RII.
- Se implementa reconciliación para verificar y recuperar operaciones pendientes sin duplicar pagos.
- Se utiliza `SKIP LOCKED` para distribuir el trabajo del reconciliador entre instancias.
- Se implementa Circuit Breaker para evitar solicitudes a la RII cuando está caída.
- Se genera una referencia con prefijo, fecha y secuencia para garantizar su unicidad e identificar el día de envío.



