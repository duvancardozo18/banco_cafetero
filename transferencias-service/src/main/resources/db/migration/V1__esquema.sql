CREATE TABLE cuenta (
    numero                VARCHAR(14)  PRIMARY KEY,
    titular_documento     VARCHAR(20)  NOT NULL,
    tipo                  VARCHAR(10)  NOT NULL CHECK (tipo IN ('AHORROS', 'CORRIENTE')),
    estado                VARCHAR(10)  NOT NULL CHECK (estado IN ('ACTIVA', 'BLOQUEADA')),
    saldo_disponible      BIGINT       NOT NULL CHECK (saldo_disponible >= 0),
    exenta_gmf            BOOLEAN      NOT NULL,
    acumulado_exento_mes  BIGINT       NOT NULL DEFAULT 0 CHECK (acumulado_exento_mes >= 0),
    mes_acumulado         VARCHAR(7)   NOT NULL
);

CREATE TABLE beneficiario (
    id                      VARCHAR(36) PRIMARY KEY,
    cuenta_origen           VARCHAR(14) NOT NULL REFERENCES cuenta (numero),
    banco_destino           VARCHAR(4)  NOT NULL,
    cuenta_destino          VARCHAR(20) NOT NULL,
    documento_beneficiario  VARCHAR(20) NOT NULL
);
CREATE INDEX ix_beneficiario_cuenta_origen ON beneficiario (cuenta_origen);

CREATE TABLE transferencia (
    id                    VARCHAR(36)  PRIMARY KEY,
    cuenta_origen         VARCHAR(14)  NOT NULL REFERENCES cuenta (numero),
    beneficiario_id       VARCHAR(36)  NOT NULL REFERENCES beneficiario (id),
    documento_cliente     VARCHAR(20)  NOT NULL,
    idempotency_key       UUID,
    hash_solicitud        VARCHAR(64),
    monto                 BIGINT       NOT NULL CHECK (monto BETWEEN 1000 AND 20000000),
    gmf                   BIGINT       NOT NULL CHECK (gmf >= 0),
    descripcion           VARCHAR(60),
    estado                VARCHAR(16)  NOT NULL CHECK (estado IN ('EN_PROCESO', 'EN_VERIFICACION', 'EXITOSA', 'RECHAZADA')),
    referencia_rii        VARCHAR(20)  NOT NULL,
    motivo_rechazo        VARCHAR(60),
    creada_utc            TIMESTAMPTZ  NOT NULL,
    actualizada_utc       TIMESTAMPTZ  NOT NULL,
    intentos_rii          INTEGER      NOT NULL DEFAULT 0,
    ultimo_envio_rii      TIMESTAMPTZ,
    proxima_verificacion  TIMESTAMPTZ
);

CREATE UNIQUE INDEX ux_transferencia_idempotencia ON transferencia (documento_cliente, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE UNIQUE INDEX ux_transferencia_referencia ON transferencia (referencia_rii);

CREATE INDEX ix_transferencia_origen_creada ON transferencia (cuenta_origen, creada_utc DESC);

CREATE INDEX ix_transferencia_pendientes ON transferencia (proxima_verificacion)
    WHERE estado IN ('EN_PROCESO', 'EN_VERIFICACION');

CREATE TABLE acumulado_diario (
    cuenta_origen  VARCHAR(14) NOT NULL REFERENCES cuenta (numero),
    fecha          DATE        NOT NULL,
    monto_total    BIGINT      NOT NULL CHECK (monto_total >= 0),
    PRIMARY KEY (cuenta_origen, fecha)
);

CREATE SEQUENCE seq_referencia_rii START WITH 1000 CACHE 50;
