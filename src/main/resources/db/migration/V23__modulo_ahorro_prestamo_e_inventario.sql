/* =====================================================================
   V23__modulo_ahorro_prestamo_e_inventario.sql
   =====================================================================
   REEMPLAZA a V13__modulo_ahorro_prestamo.sql. Era V13, pero en la base
   real de Pedidos (app_plastinnova_database) la V13 ya es
   "lista materiales" y la última aplicada es V22__reservas_generalizadas
   (revisado el 2026-11-21 con un respaldo del mismo día). Antes de
   desplegar, confirmar que nadie haya creado otra V23.
   Hasta "PARTE INVENTARIO" va el módulo de Ahorro y Préstamo como quedó
   el 2026-11-26 (estado Anulado, roles AUXILIAR, AUDITOR y EMPLEADO, y
   Usuario.email se queda); la parte de Inventario va al final.

   Agrega a la base el módulo de Ahorro y Préstamo (appPrestamosAhorrosPI).
   Va después de V22__reservas_generalizadas.sql.

   Lo que comparte con la app de pedidos:
     - Usuario: se le agrega username (opcional), con el que se entra a
       la app de Ahorro y Préstamo. Único cuando tiene valor. email se
       queda como está (obligatorio y único, UQ_Usuario_Email), acordado
       entre las apps el 2026-11-26: en Ahorro y Préstamo también se entra
       con él. Se le quita nombre_completo: el nombre y los apellidos son
       del empleado (Empleados.nombres y Empleados.apellidos).
     - Rol, Permiso, Usuario_Rol y Rol_Permiso: se agregan los roles y
       permisos del módulo. ADMIN es el mismo rol en las dos apps y recibe
       todos los permisos del módulo; los de pedidos no se tocan.

   Lo compartido sigue en dbo, y ahí se crea también Empleados (con
   Empleados_Historial). Todo lo demás es nuevo y va en su propio schema,
   prestamos (catálogos, ahorros, préstamos y sus historiales), para que
   no se mezcle con las tablas de pedidos. Las tablas con SYSTEM_VERSIONING guardan cada
   versión de sus filas en <Tabla>_Historial (ValidFrom/ValidTo, ocultas y
   en UTC): de ahí salen las novedades de los empleados por quincena y las
   reversiones.
   ===================================================================== */

-- Los índices filtrados (UQ_USUARIO_USERNAME, UQ_EMPLEADOS_USUARIO, UQ_EMPLEADOS_EMAIL,
-- UQ_PRESTAMOS_NUMERO_REFERENCIA) exigen QUOTED_IDENTIFIER prendido.
SET ANSI_NULLS ON;
SET QUOTED_IDENTIFIER ON;
GO

-- El schema del módulo. CREATE SCHEMA tiene que ir solo en su lote.
CREATE SCHEMA prestamos AUTHORIZATION dbo;
GO


/* =====================================================================
   USUARIO: USERNAME PARA LA APP DE AHORRO Y PRÉSTAMO
   =====================================================================
   NULL para los usuarios que solo usan la app de pedidos. Índice único
   FILTRADO: un UNIQUE normal de SQL Server solo admite un NULL.
   ===================================================================== */

ALTER TABLE dbo.Usuario ADD username NVARCHAR(50) NULL;
GO

CREATE UNIQUE INDEX UQ_USUARIO_USERNAME
	ON dbo.Usuario(username)
	WHERE username IS NOT NULL;
GO

-- El administrador de la app de pedidos entra también a esta como "admin".
UPDATE dbo.Usuario
SET username = 'admin'
WHERE email = 'admin@plast-innova.com.co' AND username IS NULL;
GO

-- El nombre es dato del empleado, no de la cuenta: queda en Empleados.nombres y
-- Empleados.apellidos. El correo de la cuenta (email) se queda en Usuario.
ALTER TABLE dbo.Usuario DROP COLUMN nombre_completo;
GO


/* =====================================================================
   CATÁLOGOS
   ===================================================================== */

-- Tipo de entidad: le da alcance a Estados (cada tabla tiene sus propios estados).
CREATE TABLE prestamos.Tipo_Documento(
	id_tipo_documento INT IDENTITY(1,1) PRIMARY KEY,
	tipo_documento VARCHAR(50) NOT NULL
);

CREATE TABLE prestamos.Estados(
	id_estado INT IDENTITY(1,1) PRIMARY KEY,
	id_tipo_documento INT NOT NULL,
	descripcion VARCHAR(100) NOT NULL,
	CONSTRAINT FK_ESTADOS_TIPO_DOCUMENTO
		FOREIGN KEY (id_tipo_documento) REFERENCES prestamos.Tipo_Documento(id_tipo_documento)
);

CREATE TABLE prestamos.Tipos_Plan_Ahorro(
	id_tipo_plan_ahorro INT IDENTITY(1,1) PRIMARY KEY,
	nombre VARCHAR(50) NOT NULL,
	tasa_interes DECIMAL(9,6) NOT NULL DEFAULT 0,
	periodicidad_capitalizacion VARCHAR(20) NOT NULL DEFAULT 'anual',
	mes_cierre_ciclo TINYINT,
	dia_cierre_ciclo TINYINT,
	CONSTRAINT CK_TIPOSPLAN_MES CHECK (mes_cierre_ciclo BETWEEN 1 AND 12),
	CONSTRAINT CK_TIPOSPLAN_DIA CHECK (dia_cierre_ciclo BETWEEN 1 AND 31)
);

CREATE TABLE prestamos.Tipos_Origen_Pago(
	id_tipo_origen_pago INT IDENTITY(1,1) PRIMARY KEY,
	nombre VARCHAR(50) NOT NULL
);

CREATE TABLE prestamos.Tipos_Movimiento(
	id_tipo_movimiento INT IDENTITY(1,1) PRIMARY KEY,
	nombre VARCHAR(50) NOT NULL,
	aplica_a VARCHAR(20) NOT NULL,
	es_credito BIT NOT NULL,
	CONSTRAINT CK_TIPOSMOV_APLICAA CHECK (aplica_a IN ('ahorro', 'prestamo', 'ambos'))
);

-- Sistemas de amortización de un préstamo: una fila por cada EstrategiaAmortizacion
-- del backend. "codigo" es el identificador estable con el que el backend elige la
-- estrategia; "nombre" es el texto visible y se puede cambiar sin romper nada.
CREATE TABLE prestamos.Tipos_Amortizacion(
	id_tipo_amortizacion INT IDENTITY(1,1) PRIMARY KEY,
	nombre VARCHAR(100) NOT NULL,
	codigo VARCHAR(30) NOT NULL,
	CONSTRAINT UQ_TIPOSAMORTIZACION_CODIGO UNIQUE (codigo)
);
GO


/* =====================================================================
   EMPLEADOS
   =====================================================================
   Usuario no depende de Empleados: una cuenta (por ejemplo la del
   administrador) existe sin empleado, y un empleado puede no tener
   cuenta. El enlace es opcional y va en Empleados.id_usuario.
   ===================================================================== */

-- vetado: marca editable; sale en la columna "Vetado" del reporte de seguimiento de cobro.
CREATE TABLE dbo.Empleados(
	id_empleado BIGINT IDENTITY (1,1) PRIMARY KEY,
	id_usuario INT NULL,
	numero_documento VARCHAR(20) NOT NULL,
	nombres VARCHAR(100) NOT NULL,
	apellidos VARCHAR(100) NOT NULL,
	salario_base DECIMAL(18,2) NOT NULL,
	fecha_ingreso DATE NOT NULL,
	email VARCHAR(50) NULL,
	area_id INT NULL,
	activo BIT NULL,
	vetado BIT NOT NULL CONSTRAINT DF_EMPLEADOS_VETADO DEFAULT 0,
	id_tipo_documento INT NOT NULL,
	id_estado INT NOT NULL,
	ValidFrom DATETIME2 GENERATED ALWAYS AS ROW START HIDDEN NOT NULL
		DEFAULT SYSUTCDATETIME(),
	ValidTo DATETIME2 GENERATED ALWAYS AS ROW END HIDDEN NOT NULL
		DEFAULT CONVERT(DATETIME2, '9999-12-31 23:59:59.9999999'),
	PERIOD FOR SYSTEM_TIME (ValidFrom, ValidTo),
	CONSTRAINT FK_EMPLEADOS_USUARIO FOREIGN KEY (id_usuario) REFERENCES dbo.Usuario(id),
	CONSTRAINT FK_EMPLEADOS_TIPODOC FOREIGN KEY (id_tipo_documento) REFERENCES prestamos.Tipo_Documento(id_tipo_documento),
	CONSTRAINT FK_EMPLEADOS_ESTADO FOREIGN KEY (id_estado) REFERENCES prestamos.Estados(id_estado)
)
WITH (SYSTEM_VERSIONING = ON (HISTORY_TABLE = dbo.Empleados_Historial));
GO

-- Un mismo usuario no puede quedar enlazado a más de un empleado. Índice único
-- filtrado: la mayoría de empleados no tiene usuario.
CREATE UNIQUE INDEX UQ_EMPLEADOS_USUARIO
	ON dbo.Empleados(id_usuario)
	WHERE id_usuario IS NOT NULL;
GO

-- Reemplaza a UQ_Usuario_Email: el correo ahora es del empleado.
CREATE UNIQUE INDEX UQ_EMPLEADOS_EMAIL
	ON dbo.Empleados(email)
	WHERE email IS NOT NULL;
GO


/* =====================================================================
   AHORROS
   ===================================================================== */

-- cuota_informativa / frecuencia_cuota: lo que el empleado acordó aportar al ahorro
-- normal, cada quincena o cada mes. Es informativa (no es deuda ni genera mora): sale
-- en la lista de cobro del recaudo y en los reportes. Van las dos o ninguna; el ahorro
-- a interés no la usa.
CREATE TABLE prestamos.Cuentas_Ahorro(
	id_cuenta_ahorro BIGINT IDENTITY(1,1) PRIMARY KEY,
	id_empleado BIGINT NOT NULL,
	id_tipo_plan_ahorro INT NOT NULL,
	saldo_actual DECIMAL(18,2) NOT NULL DEFAULT 0,
	fecha_vinculacion DATE NOT NULL,
	saldo_interes_acumulado DECIMAL(18,2) NOT NULL DEFAULT 0,
	fecha_ultima_capitalizacion DATE NULL,
	cuota_informativa DECIMAL(18, 2) NULL,
	frecuencia_cuota VARCHAR(20) NULL,
	id_tipo_documento INT NOT NULL,
	id_estado INT NOT NULL,
	created_at DATETIME NOT NULL DEFAULT GETDATE(),
	updated_at DATETIME NULL,
	created_by INT NULL,
	updated_by INT NULL,
	ValidFrom DATETIME2 GENERATED ALWAYS AS ROW START HIDDEN NOT NULL
		DEFAULT SYSUTCDATETIME(),
	ValidTo DATETIME2 GENERATED ALWAYS AS ROW END HIDDEN NOT NULL
		DEFAULT CONVERT(DATETIME2, '9999-12-31 23:59:59.9999999'),
	PERIOD FOR SYSTEM_TIME(ValidFrom, ValidTo),
	CONSTRAINT FK_CTAAHORRO_EMPLEADO FOREIGN KEY(id_empleado) REFERENCES dbo.Empleados(id_empleado),
	CONSTRAINT FK_CTAAHORRO_TIPOPLAN FOREIGN KEY(id_tipo_plan_ahorro) REFERENCES prestamos.Tipos_Plan_Ahorro(id_tipo_plan_ahorro),
	CONSTRAINT FK_CTAAHORRO_TIPODOC FOREIGN KEY(id_tipo_documento) REFERENCES prestamos.Tipo_Documento(id_tipo_documento),
	CONSTRAINT FK_CTAAHORRO_ESTADO FOREIGN KEY(id_estado) REFERENCES prestamos.Estados(id_estado),
	CONSTRAINT FK_CTAAHORRO_CREATEDBY FOREIGN KEY(created_by) REFERENCES dbo.Usuario(id),
	CONSTRAINT FK_CTAAHORRO_UPDATEDBY FOREIGN KEY(updated_by) REFERENCES dbo.Usuario(id),
	CONSTRAINT CK_CTAAHORRO_SALDO_POSITIVO CHECK (saldo_actual >= 0),
	-- Los "IS NOT NULL" no sobran: una comparación con NULL no da falso sino "desconocido",
	-- y una restricción solo rechaza lo falso. Sin ellos, una cuota sin frecuencia pasaba.
	CONSTRAINT CK_CTAAHORRO_CUOTA_INFORMATIVA CHECK (
		(cuota_informativa IS NULL AND frecuencia_cuota IS NULL)
		OR (cuota_informativa IS NOT NULL AND cuota_informativa > 0
			AND frecuencia_cuota IS NOT NULL AND frecuencia_cuota IN ('mensual', 'quincenal'))
	)
)
WITH (SYSTEM_VERSIONING = ON (HISTORY_TABLE = prestamos.Cuentas_Ahorro_Historial));
GO


/* =====================================================================
   PRÉSTAMOS
   ===================================================================== */

-- La solicitud lleva lo que pide el empleado: a quién, cuánto y para qué (la
-- descripción va en comentario_aprobacion). La frecuencia, el interés y el orden
-- de pago se deciden al aprobar y viven en Prestamos. id_aprobador queda NULL
-- hasta que alguien la aprueba (el backend lo toma del usuario autenticado).
CREATE TABLE prestamos.Solicitudes_Prestamo(
	id_solicitud BIGINT IDENTITY(1,1) PRIMARY KEY,
	id_empleado BIGINT NOT NULL,
	monto_solicitado DECIMAL(18,2) NOT NULL,
	id_tipo_documento INT NOT NULL,
	id_estado INT NOT NULL,
	fecha_solicitud DATETIME NOT NULL DEFAULT GETDATE(),
	id_aprobador INT NULL,
	fecha_aprobacion DATETIME NULL,
	comentario_aprobacion VARCHAR(500) NULL,
	created_at            DATETIME NOT NULL DEFAULT GETDATE(),
    updated_at            DATETIME NULL,
    ValidFrom DATETIME2 GENERATED ALWAYS AS ROW START HIDDEN NOT NULL
        DEFAULT SYSUTCDATETIME(),
    ValidTo   DATETIME2 GENERATED ALWAYS AS ROW END   HIDDEN NOT NULL
        DEFAULT CONVERT(DATETIME2, '9999-12-31 23:59:59.9999999'),
    PERIOD FOR SYSTEM_TIME (ValidFrom, ValidTo),
    CONSTRAINT FK_SOLPRESTAMO_EMPLEADO     FOREIGN KEY (id_empleado) REFERENCES dbo.Empleados(id_empleado),
    CONSTRAINT FK_SOLPRESTAMO_TIPODOC      FOREIGN KEY (id_tipo_documento) REFERENCES prestamos.Tipo_Documento(id_tipo_documento),
    CONSTRAINT FK_SOLPRESTAMO_ESTADO       FOREIGN KEY (id_estado) REFERENCES prestamos.Estados(id_estado),
    CONSTRAINT FK_SOLPRESTAMO_APROBADOR    FOREIGN KEY (id_aprobador) REFERENCES dbo.Usuario(id),
	CONSTRAINT CK_SOLPRESTAMO_MONTO_POSITIVO CHECK (monto_solicitado > 0)
)
WITH (SYSTEM_VERSIONING = ON (HISTORY_TABLE = prestamos.Solicitudes_Prestamo_Historial));

-- numero_referencia: el número de comprobante del talonario físico, con el que el
--   negocio identifica el préstamo. Lo asigna el gestor al aprobar; es opcional
--   (los préstamos históricos no lo tienen) y único cuando tiene valor.
-- tasa_interes_anual: propia del préstamo, como fracción (0.12 = 12 %; 0 = sin interés).
-- Mora, configurable por préstamo (se elige al aprobar y se puede cambiar después):
--   modo_mora         NINGUNA | POR_DIAS | POR_QUINCENA
--   unidad_mora       POR_DIAS: TASA_MENSUAL | TASA_DIARIA; POR_QUINCENA: MONTO_FIJO | PORCENTAJE_CUOTA
--   valor_mora        tasa como fracción (0.02 = 2 %) o pesos
--   orden_imputacion  en qué orden un pago cubre mora, interés y capital
CREATE TABLE prestamos.Prestamos(
    id_prestamo             BIGINT IDENTITY(1,1) PRIMARY KEY,
    id_solicitud            BIGINT NOT NULL,
    id_empleado             BIGINT NOT NULL,
    numero_referencia       VARCHAR(30) NULL,
	monto_aprobado			DECIMAL(18,2) NOT NULL,
    numero_cuotas           INT NOT NULL,
    frecuencia_pago         VARCHAR(20) NOT NULL CONSTRAINT DF_PRESTAMOS_FRECUENCIA DEFAULT 'mensual',
    tasa_interes_anual      DECIMAL(9,6) NOT NULL CONSTRAINT DF_PRESTAMOS_TASA_INTERES DEFAULT 0,
    id_tipo_amortizacion    INT NULL,
    saldo_capital_pendiente DECIMAL(18,2) NOT NULL,
    modo_mora               VARCHAR(20) NOT NULL CONSTRAINT DF_PRESTAMOS_MODO_MORA DEFAULT 'NINGUNA',
    unidad_mora             VARCHAR(20) NULL,
    valor_mora              DECIMAL(18,6) NOT NULL CONSTRAINT DF_PRESTAMOS_VALOR_MORA DEFAULT 0,
    orden_imputacion        VARCHAR(30) NOT NULL CONSTRAINT DF_PRESTAMOS_ORDEN_IMPUTACION DEFAULT 'MORA_INTERES_CAPITAL',
    id_tipo_documento       INT NOT NULL,
    id_estado               INT NOT NULL,
    created_at              DATETIME NOT NULL DEFAULT GETDATE(),
    updated_at               DATETIME NULL,
    created_by               INT NULL,
    updated_by               INT NULL,
    ValidFrom DATETIME2 GENERATED ALWAYS AS ROW START HIDDEN NOT NULL
        DEFAULT SYSUTCDATETIME(),
    ValidTo   DATETIME2 GENERATED ALWAYS AS ROW END   HIDDEN NOT NULL
        DEFAULT CONVERT(DATETIME2, '9999-12-31 23:59:59.9999999'),
    PERIOD FOR SYSTEM_TIME (ValidFrom, ValidTo),
    CONSTRAINT FK_PRESTAMOS_SOLICITUD    FOREIGN KEY (id_solicitud) REFERENCES prestamos.Solicitudes_Prestamo(id_solicitud),
    CONSTRAINT FK_PRESTAMOS_EMPLEADO     FOREIGN KEY (id_empleado) REFERENCES dbo.Empleados(id_empleado),
    CONSTRAINT FK_PRESTAMOS_TIPOAMORTIZACION FOREIGN KEY (id_tipo_amortizacion) REFERENCES prestamos.Tipos_Amortizacion(id_tipo_amortizacion),
    CONSTRAINT FK_PRESTAMOS_TIPODOC      FOREIGN KEY (id_tipo_documento) REFERENCES prestamos.Tipo_Documento(id_tipo_documento),
    CONSTRAINT FK_PRESTAMOS_ESTADO       FOREIGN KEY (id_estado) REFERENCES prestamos.Estados(id_estado),
    CONSTRAINT FK_PRESTAMOS_CREATEDBY    FOREIGN KEY (created_by) REFERENCES dbo.Usuario(id),
    CONSTRAINT FK_PRESTAMOS_UPDATEDBY    FOREIGN KEY (updated_by) REFERENCES dbo.Usuario(id),
	CONSTRAINT CK_PRESTAMOS_SALDO_POSITIVO CHECK (saldo_capital_pendiente >= 0),
	CONSTRAINT CK_PRESTAMOS_MONTO_POSITIVO CHECK (monto_aprobado > 0),
    CONSTRAINT CK_PRESTAMOS_FRECUENCIA CHECK (frecuencia_pago IN ('mensual', 'quincenal')),
    CONSTRAINT CK_PRESTAMOS_TASA_INTERES CHECK (tasa_interes_anual >= 0 AND tasa_interes_anual <= 1),
    CONSTRAINT CK_PRESTAMOS_MORA CHECK (
        (modo_mora = 'NINGUNA' AND unidad_mora IS NULL)
        OR (modo_mora = 'POR_DIAS' AND unidad_mora IN ('TASA_MENSUAL', 'TASA_DIARIA') AND valor_mora > 0)
        OR (modo_mora = 'POR_QUINCENA' AND unidad_mora IN ('MONTO_FIJO', 'PORCENTAJE_CUOTA') AND valor_mora > 0)
    ),
    CONSTRAINT CK_PRESTAMOS_ORDEN_IMPUTACION CHECK (
        orden_imputacion IN ('MORA_INTERES_CAPITAL', 'INTERES_CAPITAL_MORA', 'CAPITAL_INTERES_MORA')
    )
)
WITH (SYSTEM_VERSIONING = ON (HISTORY_TABLE = prestamos.Prestamos_Historial));
GO

-- Único cuando tiene valor (índice filtrado, como UQ_EMPLEADOS_USUARIO).
CREATE UNIQUE INDEX UQ_PRESTAMOS_NUMERO_REFERENCIA
    ON prestamos.Prestamos(numero_referencia)
    WHERE numero_referencia IS NOT NULL;
GO

-- saldo_mora: la mora generada y todavía sin pagar hasta fecha_corte_mora; la que se
-- genera después se calcula al vuelo y se suma al registrar un pago (ver CalculoMora).
CREATE TABLE prestamos.Cuotas (
    id_cuota              BIGINT IDENTITY(1,1) PRIMARY KEY,
    id_prestamo           BIGINT NOT NULL,
    numero_cuota          INT NOT NULL,
    fecha_vencimiento     DATE NOT NULL,
    valor_capital         DECIMAL(18,2) NOT NULL,
    valor_interes         DECIMAL(18,2) NOT NULL,
    saldo_pendiente_cuota DECIMAL(18,2) NOT NULL,
    saldo_mora            DECIMAL(18,2) NOT NULL CONSTRAINT DF_CUOTAS_SALDO_MORA DEFAULT 0,
    fecha_corte_mora      DATE NULL,
    id_tipo_documento     INT NOT NULL,
    id_estado             INT NOT NULL,
    created_at            DATETIME NOT NULL DEFAULT GETDATE(),
    updated_at            DATETIME NULL,
    ValidFrom DATETIME2 GENERATED ALWAYS AS ROW START HIDDEN NOT NULL
        DEFAULT SYSUTCDATETIME(),
    ValidTo   DATETIME2 GENERATED ALWAYS AS ROW END   HIDDEN NOT NULL
        DEFAULT CONVERT(DATETIME2, '9999-12-31 23:59:59.9999999'),
    PERIOD FOR SYSTEM_TIME (ValidFrom, ValidTo),
    CONSTRAINT FK_CUOTAS_PRESTAMO FOREIGN KEY (id_prestamo) REFERENCES prestamos.Prestamos(id_prestamo),
    CONSTRAINT FK_CUOTAS_TIPODOC  FOREIGN KEY (id_tipo_documento) REFERENCES prestamos.Tipo_Documento(id_tipo_documento),
    CONSTRAINT FK_CUOTAS_ESTADO   FOREIGN KEY (id_estado) REFERENCES prestamos.Estados(id_estado),
	CONSTRAINT CK_CUOTAS_SALDO_POSITIVO CHECK (saldo_pendiente_cuota >= 0),
	CONSTRAINT UQ_CUOTAS_PRESTAMO_NUMERO UNIQUE (id_prestamo, numero_cuota)
)
WITH (SYSTEM_VERSIONING = ON (HISTORY_TABLE = prestamos.Cuotas_Historial));

-- solo_prepago: el pago llegó con las cuotas al día y se aplicó completo desde la
-- última cuota del cronograma hacia atrás, sin una "cuota que tocaba".
CREATE TABLE prestamos.Pagos (
    id_pago             BIGINT IDENTITY(1,1) PRIMARY KEY,
    id_prestamo         BIGINT NOT NULL,
    id_tipo_origen_pago INT NOT NULL,
    fecha_pago          DATETIME NOT NULL DEFAULT GETDATE(),
    monto_total_pagado  DECIMAL(18,2) NOT NULL,
    solo_prepago        BIT NOT NULL CONSTRAINT DF_PAGOS_SOLO_PREPAGO DEFAULT 0,
    id_tipo_documento   INT NOT NULL,
    id_estado           INT NOT NULL,
    created_at          DATETIME NOT NULL DEFAULT GETDATE(),
    updated_at          DATETIME NULL,
    created_by          INT NULL,
    -- Otro empleado que trajo la plata cuando no la pagó el dueño del préstamo (por ejemplo, mientras
    -- tiene una novedad). NULL: la pagó él mismo.
    id_empleado_pagador BIGINT NULL,
    ValidFrom DATETIME2 GENERATED ALWAYS AS ROW START HIDDEN NOT NULL
        DEFAULT SYSUTCDATETIME(),
    ValidTo   DATETIME2 GENERATED ALWAYS AS ROW END   HIDDEN NOT NULL
        DEFAULT CONVERT(DATETIME2, '9999-12-31 23:59:59.9999999'),
    PERIOD FOR SYSTEM_TIME (ValidFrom, ValidTo),
    CONSTRAINT FK_PAGOS_PRESTAMO   FOREIGN KEY (id_prestamo) REFERENCES prestamos.Prestamos(id_prestamo),
    CONSTRAINT FK_PAGOS_TIPOORIGEN FOREIGN KEY (id_tipo_origen_pago) REFERENCES prestamos.Tipos_Origen_Pago(id_tipo_origen_pago),
    CONSTRAINT FK_PAGOS_TIPODOC    FOREIGN KEY (id_tipo_documento) REFERENCES prestamos.Tipo_Documento(id_tipo_documento),
    CONSTRAINT FK_PAGOS_ESTADO     FOREIGN KEY (id_estado) REFERENCES prestamos.Estados(id_estado),
    CONSTRAINT FK_PAGOS_PAGADOR    FOREIGN KEY (id_empleado_pagador) REFERENCES dbo.Empleados(id_empleado),
    CONSTRAINT FK_PAGOS_CREATEDBY  FOREIGN KEY (created_by) REFERENCES dbo.Usuario(id),
	CONSTRAINT CK_PAGOS_MONTO_POSITIVO CHECK (monto_total_pagado > 0)
)
WITH (SYSTEM_VERSIONING = ON (HISTORY_TABLE = prestamos.Pagos_Historial));
GO


/* =====================================================================
   LIBROS DE MOVIMIENTOS
   ===================================================================== */

CREATE TABLE prestamos.Pago_Detalle (
    id_pago_detalle        BIGINT IDENTITY(1,1) PRIMARY KEY,
    id_pago                BIGINT NOT NULL,
    id_cuota               BIGINT NOT NULL,
    valor_aplicado_capital DECIMAL(18,2) NOT NULL DEFAULT 0,
    valor_aplicado_interes DECIMAL(18,2) NOT NULL DEFAULT 0,
    valor_aplicado_mora    DECIMAL(18,2) NOT NULL DEFAULT 0,
    CONSTRAINT FK_PAGODET_PAGO  FOREIGN KEY (id_pago) REFERENCES prestamos.Pagos(id_pago),
    CONSTRAINT FK_PAGODET_CUOTA FOREIGN KEY (id_cuota) REFERENCES prestamos.Cuotas(id_cuota)
);

CREATE TABLE prestamos.Movimientos_Prestamo (
    id_movimiento_prestamo BIGINT IDENTITY(1,1) PRIMARY KEY,
    id_prestamo            BIGINT NOT NULL,
    id_pago                BIGINT NULL,
    id_tipo_movimiento     INT NOT NULL,
    monto                  DECIMAL(18,2) NOT NULL,
    saldo_resultante       DECIMAL(18,2) NOT NULL,
    created_at             DATETIME NOT NULL DEFAULT GETDATE(),
    CONSTRAINT FK_MOVPRESTAMO_PRESTAMO FOREIGN KEY (id_prestamo) REFERENCES prestamos.Prestamos(id_prestamo),
    CONSTRAINT FK_MOVPRESTAMO_PAGO     FOREIGN KEY (id_pago) REFERENCES prestamos.Pagos(id_pago),
    CONSTRAINT FK_MOVPRESTAMO_TIPOMOV  FOREIGN KEY (id_tipo_movimiento) REFERENCES prestamos.Tipos_Movimiento(id_tipo_movimiento),
	CONSTRAINT CK_MOVPRESTAMO_MONTO_POSITIVO CHECK (monto > 0)
);

-- comentario: constancia de decisiones manuales del gerente que se registran aquí
-- (por ejemplo, qué interés parcial se aplicó al cerrar una cuenta antes de tiempo).
CREATE TABLE prestamos.Movimientos_Ahorro (
    id_movimiento_ahorro     BIGINT IDENTITY(1,1) PRIMARY KEY,
    id_cuenta_ahorro         BIGINT NOT NULL,
    id_tipo_movimiento       INT NOT NULL,
    id_pago                  BIGINT NULL,
    monto                    DECIMAL(18,2) NOT NULL,
    saldo_resultante         DECIMAL(18,2) NOT NULL,
    saldo_interes_resultante DECIMAL(18,2) NULL,
    comentario               VARCHAR(500) NULL,
    created_at               DATETIME NOT NULL DEFAULT GETDATE(),
    CONSTRAINT FK_MOVAHORRO_CUENTA  FOREIGN KEY (id_cuenta_ahorro) REFERENCES prestamos.Cuentas_Ahorro(id_cuenta_ahorro),
    CONSTRAINT FK_MOVAHORRO_TIPOMOV FOREIGN KEY (id_tipo_movimiento) REFERENCES prestamos.Tipos_Movimiento(id_tipo_movimiento),
    CONSTRAINT FK_MOVAHORRO_PAGO    FOREIGN KEY (id_pago) REFERENCES prestamos.Pagos(id_pago),
	CONSTRAINT CK_MOVAHORRO_MONTO_POSITIVO CHECK (monto > 0)
);
GO


/* =====================================================================
   CRUCES, ACUERDOS, TRANSFERENCIAS DE DEUDA Y RECAUDOS
   ===================================================================== */

-- Cruce de un ahorro contra un préstamo, como registro propio. Es muchos a muchos:
-- un ahorro se puede cruzar con varios préstamos y un préstamo recibir varios ahorros.
-- id_pago es el pago real que el cruce aplicó sobre el préstamo.
CREATE TABLE prestamos.Cruces(
	id_cruce BIGINT IDENTITY(1,1) PRIMARY KEY,
	id_cuenta_ahorro BIGINT NOT NULL,
	id_prestamo BIGINT NOT NULL,
	id_pago BIGINT NOT NULL,
	monto DECIMAL(18,2) NOT NULL,
	fecha_cruce DATETIME NOT NULL DEFAULT GETDATE(),
	id_tipo_documento INT NOT NULL,
	id_estado INT NOT NULL,
	CONSTRAINT FK_CRUCES_CUENTAAHORRO FOREIGN KEY (id_cuenta_ahorro) REFERENCES prestamos.Cuentas_Ahorro(id_cuenta_ahorro),
	CONSTRAINT FK_CRUCES_PRESTAMO FOREIGN KEY (id_prestamo) REFERENCES prestamos.Prestamos(id_prestamo),
	CONSTRAINT FK_CRUCES_PAGO FOREIGN KEY (id_pago) REFERENCES prestamos.Pagos(id_pago),
	CONSTRAINT FK_CRUCES_TIPODOC FOREIGN KEY (id_tipo_documento) REFERENCES prestamos.Tipo_Documento(id_tipo_documento),
	CONSTRAINT FK_CRUCES_ESTADO FOREIGN KEY (id_estado) REFERENCES prestamos.Estados(id_estado),
	CONSTRAINT CK_CRUCES_MONTO_POSITIVO CHECK (monto > 0)
);

-- Acuerdo de no pago o de diferir una deuda: pausa de pagos, reducción de cuota o
-- cambio de frecuencia. Si el interés se congela lo decide cada acuerdo.
CREATE TABLE prestamos.Acuerdos(
	id_acuerdo BIGINT IDENTITY(1,1) PRIMARY KEY,
	id_prestamo BIGINT NOT NULL,
	tipo_acuerdo VARCHAR(30) NOT NULL,
	fecha_inicio DATE NOT NULL,
	fecha_fin DATE NULL,
	congela_interes BIT NOT NULL,
	cantidad_periodos INT NULL,
	nueva_frecuencia VARCHAR(20) NULL,
	motivo VARCHAR(500) NOT NULL,
	id_aprobador INT NOT NULL,
	created_at DATETIME NOT NULL DEFAULT GETDATE(),
	id_tipo_documento INT NOT NULL,
	id_estado INT NOT NULL,
	CONSTRAINT FK_ACUERDOS_PRESTAMO FOREIGN KEY (id_prestamo) REFERENCES prestamos.Prestamos(id_prestamo),
	CONSTRAINT FK_ACUERDOS_APROBADOR FOREIGN KEY (id_aprobador) REFERENCES dbo.Usuario(id),
	CONSTRAINT FK_ACUERDOS_TIPODOC FOREIGN KEY (id_tipo_documento) REFERENCES prestamos.Tipo_Documento(id_tipo_documento),
	CONSTRAINT FK_ACUERDOS_ESTADO FOREIGN KEY (id_estado) REFERENCES prestamos.Estados(id_estado),
	CONSTRAINT CK_ACUERDOS_TIPO CHECK (tipo_acuerdo IN ('PAUSA_DE_PAGOS', 'REDUCCION_DE_CUOTA', 'CAMBIO_DE_FRECUENCIA')),
	CONSTRAINT CK_ACUERDOS_NUEVAFRECUENCIA CHECK (nueva_frecuencia IN ('mensual', 'quincenal'))
);

-- Deuda que pasa de un empleado a otro: el préstamo de origen queda en saldo 0
-- (estado "Transferido", no "Pagado") y el destino recibe el saldo en un préstamo
-- nuevo o sumado a uno que ya tenía. Siempre hay un préstamo de destino.
CREATE TABLE prestamos.Transferencias_Deuda(
	id_transferencia BIGINT IDENTITY(1,1) PRIMARY KEY,
	id_prestamo_origen BIGINT NOT NULL,
	id_empleado_origen BIGINT NOT NULL,
	id_prestamo_destino BIGINT NOT NULL,
	id_empleado_destino BIGINT NOT NULL,
	monto_transferido DECIMAL(18,2) NOT NULL,
	tipo_resultado VARCHAR(30) NOT NULL,
	motivo VARCHAR(500) NOT NULL,
	id_aprobador INT NOT NULL,
	fecha_transferencia DATETIME NOT NULL DEFAULT GETDATE(),
	id_tipo_documento INT NOT NULL,
	id_estado INT NOT NULL,
	CONSTRAINT FK_TRANSFDEUDA_PRESTAMOORIGEN FOREIGN KEY (id_prestamo_origen) REFERENCES prestamos.Prestamos(id_prestamo),
	CONSTRAINT FK_TRANSFDEUDA_EMPORIGEN FOREIGN KEY (id_empleado_origen) REFERENCES dbo.Empleados(id_empleado),
	CONSTRAINT FK_TRANSFDEUDA_PRESTAMODESTINO FOREIGN KEY (id_prestamo_destino) REFERENCES prestamos.Prestamos(id_prestamo),
	CONSTRAINT FK_TRANSFDEUDA_EMPDESTINO FOREIGN KEY (id_empleado_destino) REFERENCES dbo.Empleados(id_empleado),
	CONSTRAINT FK_TRANSFDEUDA_APROBADOR FOREIGN KEY (id_aprobador) REFERENCES dbo.Usuario(id),
	CONSTRAINT FK_TRANSFDEUDA_TIPODOC FOREIGN KEY (id_tipo_documento) REFERENCES prestamos.Tipo_Documento(id_tipo_documento),
	CONSTRAINT FK_TRANSFDEUDA_ESTADO FOREIGN KEY (id_estado) REFERENCES prestamos.Estados(id_estado),
	CONSTRAINT CK_TRANSFDEUDA_MONTO_POSITIVO CHECK (monto_transferido > 0),
	CONSTRAINT CK_TRANSFDEUDA_TIPORESULTADO CHECK (tipo_resultado IN ('PRESTAMO_NUEVO', 'SUMADO_A_EXISTENTE'))
);

-- Ventana de recaudo: se abre desde el día 5 o el 20 de cada mes y la cierra un
-- gestor. Mientras está abierta ningún pago es tardío. Solo hay una abierta a la vez.
CREATE TABLE prestamos.Recaudos(
    id_recaudo         BIGINT IDENTITY(1,1) PRIMARY KEY,
    fecha_apertura     DATETIME NOT NULL,
    id_usuario_abre    INT NOT NULL,
    fecha_cierre       DATETIME NULL,
    id_usuario_cierra  INT NULL,
    id_tipo_documento  INT NOT NULL,
    id_estado          INT NOT NULL,
    CONSTRAINT FK_RECAUDOS_USUARIO_ABRE   FOREIGN KEY (id_usuario_abre)   REFERENCES dbo.Usuario(id),
    CONSTRAINT FK_RECAUDOS_USUARIO_CIERRA FOREIGN KEY (id_usuario_cierra) REFERENCES dbo.Usuario(id),
    CONSTRAINT FK_RECAUDOS_TIPODOC        FOREIGN KEY (id_tipo_documento) REFERENCES prestamos.Tipo_Documento(id_tipo_documento),
    CONSTRAINT FK_RECAUDOS_ESTADO         FOREIGN KEY (id_estado)         REFERENCES prestamos.Estados(id_estado)
);
GO


/* =====================================================================
   ÍNDICES PARA LAS CONSULTAS
   =====================================================================
   Sin ellos, cada consulta "los pagos de este préstamo" o "el historial
   de este empleado" recorre la tabla entera: con los datos de un año no
   se nota, pero con años en producción las pantallas y las reversiones se
   vuelven lentas. Cada uno sale de una consulta real de la aplicación.
   Las tablas de historial solo traen el índice por período (ValidTo,
   ValidFrom); las consultas las filtran por su llave y su ValidFrom
   (reversiones, novedades de cada quincena, pausas de pagos).
   ===================================================================== */

-- Las cuotas de un rango de quincenas (planilla, cartera, Inicio, lista de cobro).
CREATE INDEX IX_CUOTAS_FECHA_VENCIMIENTO ON prestamos.Cuotas(fecha_vencimiento);
CREATE INDEX IX_PAGOS_PRESTAMO ON prestamos.Pagos(id_prestamo, fecha_pago);
CREATE INDEX IX_PAGO_DETALLE_PAGO ON prestamos.Pago_Detalle(id_pago);
CREATE INDEX IX_PAGO_DETALLE_CUOTA ON prestamos.Pago_Detalle(id_cuota);
CREATE INDEX IX_MOVIMIENTOS_PRESTAMO_PRESTAMO ON prestamos.Movimientos_Prestamo(id_prestamo);
CREATE INDEX IX_MOVIMIENTOS_PRESTAMO_PAGO ON prestamos.Movimientos_Prestamo(id_pago) WHERE id_pago IS NOT NULL;
-- Los movimientos de una cuenta en orden (detalle, extracto, interés de cada día 1, saldos al cierre).
CREATE INDEX IX_MOVIMIENTOS_AHORRO_CUENTA ON prestamos.Movimientos_Ahorro(id_cuenta_ahorro, created_at);
CREATE INDEX IX_MOVIMIENTOS_AHORRO_PAGO ON prestamos.Movimientos_Ahorro(id_pago) WHERE id_pago IS NOT NULL;
CREATE INDEX IX_PRESTAMOS_EMPLEADO ON prestamos.Prestamos(id_empleado);
CREATE INDEX IX_CUENTAS_AHORRO_EMPLEADO ON prestamos.Cuentas_Ahorro(id_empleado);
CREATE INDEX IX_SOLICITUDES_PRESTAMO_EMPLEADO ON prestamos.Solicitudes_Prestamo(id_empleado);
CREATE INDEX IX_SOLICITUDES_PRESTAMO_ESTADO ON prestamos.Solicitudes_Prestamo(id_estado);
CREATE INDEX IX_ACUERDOS_PRESTAMO ON prestamos.Acuerdos(id_prestamo);
CREATE INDEX IX_CRUCES_PRESTAMO ON prestamos.Cruces(id_prestamo);
CREATE INDEX IX_CRUCES_CUENTA_AHORRO ON prestamos.Cruces(id_cuenta_ahorro);
CREATE INDEX IX_CRUCES_PAGO ON prestamos.Cruces(id_pago);
GO

-- Historiales: la llave y desde cuándo valía cada versión.
CREATE INDEX IX_EMPLEADOS_HISTORIAL_EMPLEADO ON dbo.Empleados_Historial(id_empleado, ValidFrom);
CREATE INDEX IX_CUENTAS_AHORRO_HISTORIAL_CUENTA ON prestamos.Cuentas_Ahorro_Historial(id_cuenta_ahorro, ValidFrom);
CREATE INDEX IX_SOLICITUDES_PRESTAMO_HISTORIAL_SOLICITUD ON prestamos.Solicitudes_Prestamo_Historial(id_solicitud, ValidFrom);
CREATE INDEX IX_PRESTAMOS_HISTORIAL_PRESTAMO ON prestamos.Prestamos_Historial(id_prestamo, ValidFrom);
CREATE INDEX IX_CUOTAS_HISTORIAL_PRESTAMO ON prestamos.Cuotas_Historial(id_prestamo, ValidFrom);
-- Los cambios de las cuotas en un rango de tiempo (reversión de la apertura o el cierre de un recaudo).
CREATE INDEX IX_CUOTAS_HISTORIAL_VALIDO_DESDE ON prestamos.Cuotas_Historial(ValidFrom);
CREATE INDEX IX_PAGOS_HISTORIAL_PRESTAMO ON prestamos.Pagos_Historial(id_prestamo, ValidFrom);
CREATE INDEX IX_PAGOS_HISTORIAL_PAGO ON prestamos.Pagos_Historial(id_pago, ValidFrom);
GO


/* =====================================================================
   DATOS DE LOS CATÁLOGOS
   =====================================================================
   El backend busca estas filas por su nombre, nunca por su id.
   ===================================================================== */

INSERT INTO prestamos.Tipo_Documento (tipo_documento) VALUES
    ('EMPLEADOS'), ('SOLICITUDES_PRESTAMO'), ('PRESTAMOS'), ('CUOTAS'), ('PAGOS'),
    ('CUENTAS_AHORRO'), ('CRUCES'), ('ACUERDOS'), ('TRANSFERENCIAS_DEUDA'), ('RECAUDOS');
GO

-- EMPLEADOS: además de Activo/Retirado, las novedades por las que no puede pagar por
--   un tiempo (salen junto a su nombre, cada una con su color).
-- CUOTAS: Cancelada = reemplazada por un cronograma nuevo (reducción de cuota o
--   transferencia), o seguía pendiente cuando se anuló el préstamo; Prepagada = saldada
--   por adelantado con el excedente de un pago; Transferida = seguía sin pagar cuando la
--   deuda pasó a otro empleado.
-- PRESTAMOS: Transferido = el saldo llegó a 0 porque la deuda pasó a otro empleado;
--   Anulado = dejó de cobrarse (se anuló con un motivo; lo ya pagado se queda). Va al
--   final para no cambiar los ids de los demás estados.
INSERT INTO prestamos.Estados (id_tipo_documento, descripcion)
SELECT td.id_tipo_documento, e.descripcion
FROM (VALUES
    ( 1, 'EMPLEADOS',            'Activo'),
    ( 2, 'EMPLEADOS',            'Retirado'),
    ( 3, 'EMPLEADOS',            'Vacaciones'),
    ( 4, 'EMPLEADOS',            'Incapacidad'),
    ( 5, 'EMPLEADOS',            'Licencia'),
    ( 6, 'EMPLEADOS',            'Acuerdo'),
    ( 7, 'SOLICITUDES_PRESTAMO', 'Pendiente'),
    ( 8, 'SOLICITUDES_PRESTAMO', 'Aprobada'),
    ( 9, 'SOLICITUDES_PRESTAMO', 'Rechazada'),
    (10, 'PRESTAMOS',            'Activo'),
    (11, 'PRESTAMOS',            'Pagado'),
    (12, 'PRESTAMOS',            'Transferido'),
    (13, 'CUOTAS',               'Pendiente'),
    (14, 'CUOTAS',               'Pagada'),
    (15, 'CUOTAS',               'Vencida'),
    (16, 'CUOTAS',               'Cancelada'),
    (17, 'CUOTAS',               'Prepagada'),
    (18, 'CUOTAS',               'Transferida'),
    (19, 'PAGOS',                'Aplicado'),
    (20, 'CUENTAS_AHORRO',       'Activa'),
    (21, 'CUENTAS_AHORRO',       'Liquidada'),
    (22, 'CRUCES',               'Aplicado'),
    (23, 'ACUERDOS',             'Activo'),
    (24, 'ACUERDOS',             'Finalizado'),
    (25, 'TRANSFERENCIAS_DEUDA', 'Aplicada'),
    (26, 'RECAUDOS',             'Abierto'),
    (27, 'RECAUDOS',             'Cerrado'),
    (28, 'PRESTAMOS',            'Anulado')
) AS e(orden, tipo_documento, descripcion)
JOIN prestamos.Tipo_Documento td ON td.tipo_documento = e.tipo_documento
ORDER BY e.orden;
GO

-- Una fila por cada EstrategiaAmortizacion implementada (prestamos/service/amortizacion):
-- nunca una que no tenga quién la calcule.
INSERT INTO prestamos.Tipos_Amortizacion (nombre, codigo) VALUES
    ('Capital fijo, interés sobre saldo', 'CAPITAL_FIJO'),
    ('Cuota fija (francés)',              'CUOTA_FIJA'),
    ('Interés simple sobre el monto',     'INTERES_SIMPLE'),
    ('Capital al final (americano)',      'CAPITAL_AL_FINAL');
GO

-- Ahorro normal (sin interés) y ahorro a interés (1 % mensual simple, ciclo anual
-- que cierra el 30 de noviembre).
INSERT INTO prestamos.Tipos_Plan_Ahorro (nombre, tasa_interes, periodicidad_capitalizacion, mes_cierre_ciclo, dia_cierre_ciclo) VALUES
    ('Ahorro normal',    0,    'ninguna', NULL, NULL),
    ('Ahorro a interés', 0.01, 'mensual', 11,   30);
GO

INSERT INTO prestamos.Tipos_Origen_Pago (nombre) VALUES ('Nómina'), ('Efectivo'), ('Cruce con ahorro'), ('Transferencia');
GO

-- es_credito: el movimiento aumenta el saldo (1) o lo disminuye (0).
INSERT INTO prestamos.Tipos_Movimiento (nombre, aplica_a, es_credito) VALUES
    ('Aporte',                          'ahorro',   1),
    ('Retiro',                          'ahorro',   0),
    ('Capitalización de interés',       'ahorro',   1),
    ('Desembolso',                      'prestamo', 1),
    ('Abono a cuota',                   'prestamo', 0),
    ('Cruce de ahorro con préstamo',    'ambos',    0),
    ('Capitalización parcial',          'ahorro',   1),
    ('Transferencia de deuda (salida)', 'prestamo', 0),
    ('Transferencia de deuda (entrada)','prestamo', 1),
    -- Pasar todo el interés acumulado de una cuenta a su base (cuenta por cuenta, al cierre del ciclo).
    ('Capitalización a la base',        'ahorro',   1);
GO


/* =====================================================================
   ROLES Y PERMISOS DEL MÓDULO
   =====================================================================
   La autorización de cada endpoint pide estos permisos (@PreAuthorize).
   Revertir una operación no es un permiso: es solo del rol ADMIN.

   Todo en un solo lote para que @Permisos (los del módulo) sirva a
   todos los INSERT: los roles del módulo solo reciben permisos de esa
   lista, nunca los de pedidos. ADMIN ya existe: no se crea, solo recibe
   los permisos del módulo. Los NOT EXISTS evitan duplicar lo que ya esté.
   ===================================================================== */

DECLARE @Permisos TABLE (codigo NVARCHAR(100) PRIMARY KEY, descripcion NVARCHAR(255));
INSERT INTO @Permisos (codigo, descripcion) VALUES
    ('empleado:ver',              N'Ver el listado y detalle de empleados'),
    ('empleado:crear',            N'Registrar un empleado nuevo'),
    ('empleado:editar',           N'Editar los datos de un empleado existente'),
    ('prestamo:ver',              N'Ver el listado y detalle de préstamos'),
    ('prestamo:solicitar',        N'Registrar una solicitud de préstamo'),
    ('prestamo:aprobar',          N'Aprobar o rechazar una solicitud de préstamo'),
    ('prestamo:generar_cronograma',N'Generar el cronograma de cuotas de un préstamo'),
    ('prestamo:registrar_pago',   N'Registrar un pago de cuota'),
    ('prestamo:ver_movimientos',  N'Ver el historial de movimientos de un préstamo'),
    ('acuerdo:crear',             N'Registrar un acuerdo de no pago/diferimiento'),
    ('acuerdo:ver',               N'Ver los acuerdos registrados sobre un préstamo'),
    ('transferencia:crear',       N'Transferir la deuda de un préstamo a otro empleado'),
    ('transferencia:ver',         N'Ver el historial de transferencias de un préstamo'),
    ('ahorro:ver',                N'Ver el listado y detalle de cuentas de ahorro'),
    ('ahorro:crear_cuenta',       N'Abrir una cuenta de ahorro nueva'),
    ('ahorro:aportar',            N'Registrar un aporte a una cuenta de ahorro'),
    ('ahorro:retirar',            N'Registrar un retiro de una cuenta de ahorro'),
    ('ahorro:liquidar',           N'Liquidar una cuenta de ahorro'),
    ('ahorro_interes:ver',          N'Ver el listado y detalle de cuentas de ahorro a interés'),
    ('ahorro_interes:crear_cuenta', N'Abrir una cuenta de ahorro a interés'),
    ('ahorro_interes:aportar',      N'Registrar un aporte a una cuenta de ahorro a interés'),
    ('ahorro_interes:retirar',      N'Registrar un retiro (de la base o solo del interés) de un ahorro a interés'),
    ('ahorro_interes:liquidar',     N'Liquidar una cuenta de ahorro a interés'),
    ('ahorro_interes:capitalizar',  N'Ejecutar la capitalización de interés (manual o parcial)'),
    ('cruce:crear',               N'Cruzar un ahorro contra un préstamo'),
    ('cruce:ver',                 N'Ver el historial de cruces de una cuenta o préstamo'),
    ('recaudo:abrir',             N'Abrir una ventana de recaudo'),
    ('recaudo:cerrar',            N'Cerrar la ventana de recaudo abierta'),
    ('recaudo:ver',               N'Ver el recaudo actual y su historial'),
    ('reporte:ver_cartera',       N'Ver el reporte de cartera por empleado'),
    ('reporte:ver_resumen',       N'Ver el resumen general de la empresa'),
    ('reporte:ver_cuotas_vencidas',N'Ver el reporte de cuotas vencidas'),
    ('usuario:ver',               N'Ver el listado de usuarios del sistema'),
    ('usuario:crear',             N'Crear una cuenta de usuario nueva'),
    ('usuario:editar',            N'Editar el rol o estado de una cuenta de usuario'),
    ('rol:ver',                   N'Ver los roles y sus permisos'),
    ('rol:crear',                 N'Crear un rol nuevo con un conjunto de permisos'),
    ('catalogo:ver',              N'Ver los catálogos del sistema (tipos, estados, etc.)'),
    -- Autoservicio: lo propio del empleado enlazado al usuario (Empleados.id_usuario), nunca lo de otro.
    ('mi_cuenta:ver',             N'Ver mis propios préstamos, cuotas, ahorros y movimientos'),
    ('mi_cuenta:solicitar',       N'Pedir un préstamo para mí mismo');

INSERT INTO dbo.Permiso (codigo, descripcion)
SELECT mp.codigo, mp.descripcion
FROM @Permisos mp
WHERE NOT EXISTS (SELECT 1 FROM dbo.Permiso p WHERE p.codigo = mp.codigo);

INSERT INTO dbo.Rol (codigo, descripcion)
SELECT v.codigo, v.descripcion
FROM (VALUES
    ('GERENTE',  N'Gerente de Ahorro y Préstamo: todo lo operativo, también aprobar, transferir y acordar'),
    ('GESTOR',   N'Gestor de Ahorro y Préstamo: todo el trabajo del módulo menos usuarios y roles'),
    ('AUXILIAR', N'Auxiliar de recaudo: atiende la lista de cobro y registra pagos y aportes'),
    ('AUDITOR',  N'Auditor: consulta todo y descarga reportes, sin registrar ni cambiar nada'),
    ('EMPLEADO', N'Empleado: ve solo sus préstamos y ahorros, y pide préstamos para sí mismo')
) AS v(codigo, descripcion)
WHERE NOT EXISTS (SELECT 1 FROM dbo.Rol r WHERE r.codigo = v.codigo);

-- Qué permisos del módulo recibe cada rol.
-- ADMIN: todos. GERENTE: todo lo operativo, sin usuarios, roles ni catálogos.
-- GESTOR: todo menos usuario:* y rol:*; lo que registre por error lo deshace el
-- administrador (ver ReversionController). AUXILIAR: la caja del recaudo (consulta y registra
-- pagos y aportes; no abre ni cierra el recaudo, no abre cuentas, no retira ni aprueba).
-- AUDITOR: solo consulta y reportes. EMPLEADO: solo lo suyo (mi_cuenta:*).
-- Los nombres de los roles de pedidos (COORDINADOR, SUPERVISOR, OPERADOR, GERENCIA) no se usan.
INSERT INTO dbo.Rol_Permiso (rol_id, permiso_id)
SELECT r.id, p.id
FROM @Permisos mp
JOIN dbo.Permiso p ON p.codigo = mp.codigo
JOIN dbo.Rol r ON
       r.codigo = 'ADMIN'
    OR (r.codigo = 'GERENTE'
        AND mp.codigo NOT IN ('usuario:ver', 'usuario:crear', 'usuario:editar', 'rol:ver', 'rol:crear', 'catalogo:ver'))
    OR (r.codigo = 'GESTOR'
        AND mp.codigo NOT LIKE 'usuario:%' AND mp.codigo NOT LIKE 'rol:%')
    OR (r.codigo = 'AUXILIAR'
        AND mp.codigo IN (
            'empleado:ver',
            'prestamo:ver', 'prestamo:ver_movimientos', 'prestamo:registrar_pago',
            'acuerdo:ver', 'transferencia:ver', 'cruce:ver',
            'ahorro:ver', 'ahorro:aportar',
            'ahorro_interes:ver', 'ahorro_interes:aportar',
            'recaudo:ver'))
    OR (r.codigo = 'AUDITOR'
        AND mp.codigo IN (
            'empleado:ver',
            'prestamo:ver', 'prestamo:ver_movimientos', 'acuerdo:ver', 'transferencia:ver', 'cruce:ver',
            'ahorro:ver', 'ahorro_interes:ver',
            'recaudo:ver',
            'reporte:ver_cartera', 'reporte:ver_resumen', 'reporte:ver_cuotas_vencidas'))
    OR (r.codigo = 'EMPLEADO'
        AND mp.codigo IN ('mi_cuenta:ver', 'mi_cuenta:solicitar'))
WHERE NOT EXISTS (SELECT 1 FROM dbo.Rol_Permiso rp WHERE rp.rol_id = r.id AND rp.permiso_id = p.id);
GO


/* =====================================================================
   =====================================================================
   PARTE INVENTARIO DE ACTIVOS TI (InventarioActivos)
   =====================================================================
   =====================================================================
   Mismo criterio que Ahorro y Préstamo:
     - Lo compartido sigue en dbo: Usuario, Rol, Usuario_Rol, Empleados, y
       ahora también Areas (Empleados.area_id ya existía, pero no apuntaba a
       ninguna tabla).
     - Lo propio de Inventario (activos, asignaciones, tickets, licencias,
       mantenimientos, auditoría...) va en su propio schema, inventario.
       Esas tablas NO se crean aquí: las crea Entity Framework con sus
       migraciones (HasDefaultSchema("inventario"), historial de EF en
       inventario.__EFMigrationsHistory). Flyway solo deja creado el schema.

   Este archivo solo trae estructura y catálogos. Los 2 usuarios actuales de
   Inventario y los datos de sus tablas se pasan UNA vez, en el corte, con
   un script aparte (no aquí: Flyway corre en cualquier ambiente, y no debe
   depender de la base InventarioActivos ni llevar hashes de contraseñas).
   ===================================================================== */

CREATE SCHEMA inventario AUTHORIZATION dbo;
GO


/* =====================================================================
   ÁREAS (compartida)
   =====================================================================
   El área es un dato del empleado, y los empleados son de todas las apps.
   Se cargan las 6 áreas de Inventario con sus mismos ids, así las filas
   que se traigan de InventarioActivos no hay que remapearlas.
   ===================================================================== */

CREATE TABLE dbo.Areas(
	id INT IDENTITY(1,1) PRIMARY KEY,
	nombre NVARCHAR(100) NOT NULL,
	descripcion NVARCHAR(200) NULL,
	activo BIT NOT NULL CONSTRAINT DF_AREAS_ACTIVO DEFAULT 1,
	CONSTRAINT UQ_AREAS_NOMBRE UNIQUE (nombre)
);
GO

SET IDENTITY_INSERT dbo.Areas ON;
INSERT INTO dbo.Areas (id, nombre) VALUES
    (1, N'Tecnología'), (2, N'Producción'), (3, N'Contabilidad'),
    (4, N'Recursos Humanos'), (5, N'Administración'), (6, N'Ventas');
SET IDENTITY_INSERT dbo.Areas OFF;
GO

-- Empleados.area_id queda enlazado a Areas (sigue siendo opcional).
ALTER TABLE dbo.Empleados
	ADD CONSTRAINT FK_EMPLEADOS_AREA FOREIGN KEY (area_id) REFERENCES dbo.Areas(id);
GO


/* =====================================================================
   EMPLEADOS: UN DOCUMENTO, UNA PERSONA
   =====================================================================
   El número de documento es lo que identifica a la persona entre las apps
   (Inventario ya lo tenía único). Revisado: en prestamo_ahorro no hay
   documentos repetidos entre sus 140 empleados.
   ===================================================================== */

CREATE UNIQUE INDEX UQ_EMPLEADOS_NUMERO_DOCUMENTO
	ON dbo.Empleados(numero_documento);
GO

/* DECISIÓN PENDIENTE (hablar con Ahorro y Préstamo):
   salario_base, fecha_ingreso, id_tipo_documento e id_estado son NOT NULL,
   así que Inventario no puede registrar un empleado por su cuenta (no conoce
   su salario ni su fecha de ingreso). Dos caminos:
     A) (recomendado) Los empleados los registra solo Ahorro y Préstamo;
        Inventario los lee y los elige al asignar activos o abrir tickets.
        No hace falta cambiar nada aquí.
     B) Que Inventario también registre empleados: entonces esas columnas
        tienen que admitir NULL (o tener un valor por defecto), así:
          ALTER TABLE dbo.Empleados ALTER COLUMN salario_base DECIMAL(18,2) NULL;
          ALTER TABLE dbo.Empleados ALTER COLUMN fecha_ingreso DATE NULL;
          ALTER TABLE dbo.Empleados ADD CONSTRAINT DF_EMPLEADOS_TIPODOC DEFAULT 1 FOR id_tipo_documento; -- EMPLEADOS
          ALTER TABLE dbo.Empleados ADD CONSTRAINT DF_EMPLEADOS_ESTADO  DEFAULT 1 FOR id_estado;         -- Activo
        y la app de Préstamo tiene que soportar empleados sin salario. */


/* =====================================================================
   USUARIO: ÚLTIMO ACCESO
   =====================================================================
   Inventario entra con username (la columna que agregó Ahorro y Préstamo)
   y registra la fecha del último ingreso. Opcional: las otras apps pueden
   ignorarla o empezar a llenarla.
   ===================================================================== */

ALTER TABLE dbo.Usuario ADD ultimo_acceso DATETIME2 NULL;
GO


/* =====================================================================
   ROLES DE INVENTARIO
   =====================================================================
   Inventario autoriza por NOMBRE de rol ([Authorize(Roles = "...")]), no
   por permisos, así que los códigos tienen que quedar idénticos a los de
   la app (con la tilde de "Técnico TI"). No reciben permisos: los permisos
   de dbo.Permiso son de Pedidos y de Ahorro y Préstamo. Ninguno de estos
   nombres choca con ADMIN, COORDINADOR, GERENCIA, OPERADOR, SUPERVISOR,
   GERENTE, GESTOR, AUXILIAR, AUDITOR ni EMPLEADO.
   ===================================================================== */

INSERT INTO dbo.Rol (codigo, descripcion)
SELECT v.codigo, v.descripcion
FROM (VALUES
    (N'Administrador', N'Inventario TI: acceso total, incluidos usuarios'),
    (N'Técnico TI',    N'Inventario TI: registra activos, asignaciones, mantenimientos y tickets'),
    (N'Consulta',      N'Inventario TI: solo consulta'),
    (N'Solicitante',   N'Inventario TI: portal de tickets; la cuenta debe estar enlazada a un empleado')
) AS v(codigo, descripcion)
WHERE NOT EXISTS (SELECT 1 FROM dbo.Rol r WHERE r.codigo = v.codigo);
GO
