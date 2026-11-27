/* =====================================================================
   V24__inventario_tablas.sql
   =====================================================================
   Crea las 22 tablas de Inventario de Activos TI (InventarioActivos) en
   el schema inventario, que dejó creado el V23.

   Es el SQL que genera Entity Framework para la migración
   20261127113627_Inicial (dotnet ef migrations script), sin sus
   BEGIN TRANSACTION / COMMIT porque Flyway ya maneja la transacción.
   NO editar a mano.

   EF y Flyway:
     - Flyway es el único que cambia la base. La app nunca crea ni cambia
       tablas, y nadie debe correr "dotnet ef database update" contra
       esta base.
     - El INSERT del final registra la migración en
       inventario.__EFMigrationsHistory: así EF da estas tablas por creadas.
     - Un cambio futuro al modelo de Inventario: primero
       "dotnet ef migrations add <Nombre>" y después su SQL
       ("dotnet ef migrations script 20261127113627_Inicial <Nombre>")
       en una V nueva de Flyway.
     - Las tablas compartidas (dbo.Usuario, dbo.Usuario_Rol, dbo.Rol,
       dbo.Empleados, dbo.Areas, prestamos.Estados) están excluidas de las
       migraciones de EF. Aquí solo se les apunta con llaves foráneas.

   Las semillas son los catálogos estados_activo, marcas y tipos_activo.
   Los datos reales de la base InventarioActivos se pasan una vez, en el
   corte, con InventarioActivos/deploy/unificacion/05_traspaso_inventario.sql.
   ===================================================================== */

SET ANSI_NULLS ON;
SET QUOTED_IDENTIFIER ON;
GO

IF OBJECT_ID(N'[inventario].[__EFMigrationsHistory]') IS NULL
BEGIN
    CREATE TABLE [inventario].[__EFMigrationsHistory] (
        [MigrationId] nvarchar(150) NOT NULL,
        [ProductVersion] nvarchar(32) NOT NULL,
        CONSTRAINT [PK___EFMigrationsHistory] PRIMARY KEY ([MigrationId])
    );
END;
GO


CREATE TABLE [inventario].[auditoria] (
    [id] bigint NOT NULL IDENTITY,
    [usuario_id] int NOT NULL,
    [fecha_hora] datetime2 NOT NULL,
    [entidad] varchar(50) NOT NULL,
    [registro_id] int NOT NULL,
    [accion] varchar(50) NOT NULL,
    [campo] varchar(100) NULL,
    [valor_anterior] varchar(max) NULL,
    [valor_nuevo] varchar(max) NULL,
    CONSTRAINT [pk_auditoria] PRIMARY KEY ([id]),
    CONSTRAINT [fk_auditoria_usuario_usuario_id] FOREIGN KEY ([usuario_id]) REFERENCES [dbo].[Usuario] ([id]) ON DELETE NO ACTION
);

CREATE TABLE [inventario].[estados_activo] (
    [id] int NOT NULL IDENTITY,
    [nombre] varchar(40) NOT NULL,
    CONSTRAINT [pk_estados_activo] PRIMARY KEY ([id])
);

CREATE TABLE [inventario].[marcas] (
    [id] int NOT NULL IDENTITY,
    [nombre] varchar(50) NOT NULL,
    [activo] bit NOT NULL,
    CONSTRAINT [pk_marcas] PRIMARY KEY ([id])
);

CREATE TABLE [inventario].[proveedores] (
    [id] int NOT NULL IDENTITY,
    [nombre] varchar(150) NOT NULL,
    [nit] varchar(30) NULL,
    [telefono] varchar(30) NULL,
    [correo] varchar(150) NULL,
    [activo] bit NOT NULL,
    CONSTRAINT [pk_proveedores] PRIMARY KEY ([id])
);

CREATE TABLE [inventario].[tipos_activo] (
    [id] int NOT NULL IDENTITY,
    [nombre] varchar(50) NOT NULL,
    [descripcion] varchar(200) NULL,
    [prefijo] nvarchar(max) NULL,
    [vida_util_meses] int NULL,
    CONSTRAINT [pk_tipos_activo] PRIMARY KEY ([id])
);

CREATE TABLE [inventario].[ubicaciones] (
    [id] int NOT NULL IDENTITY,
    [nombre] varchar(100) NOT NULL,
    [descripcion] varchar(200) NULL,
    [activo] bit NOT NULL,
    CONSTRAINT [pk_ubicaciones] PRIMARY KEY ([id])
);

CREATE TABLE [inventario].[licencias] (
    [id] int NOT NULL IDENTITY,
    [software] nvarchar(150) NOT NULL,
    [fabricante] nvarchar(100) NULL,
    [edicion] nvarchar(100) NULL,
    [tipo_licencia] nvarchar(40) NOT NULL,
    [cantidad] int NOT NULL,
    [referencia] nvarchar(100) NULL,
    [proveedor_id] int NULL,
    [fecha_compra] date NULL,
    [fecha_vencimiento] date NULL,
    [costo] decimal(18,2) NULL,
    [observaciones] nvarchar(500) NULL,
    [activa] bit NOT NULL,
    CONSTRAINT [pk_licencias] PRIMARY KEY ([id]),
    CONSTRAINT [fk_licencias_proveedores_proveedor_id] FOREIGN KEY ([proveedor_id]) REFERENCES [inventario].[proveedores] ([id]) ON DELETE NO ACTION
);

CREATE TABLE [inventario].[activos] (
    [id] int NOT NULL IDENTITY,
    [codigo_activo] varchar(30) NOT NULL,
    [tipo_activo_id] int NOT NULL,
    [marca_id] int NOT NULL,
    [modelo] nvarchar(max) NULL,
    [numero_serie] nvarchar(max) NOT NULL,
    [estado_id] int NOT NULL,
    [ubicacion_id] int NULL,
    [observaciones] nvarchar(max) NULL,
    [fecha_registro] datetime2 NOT NULL,
    [registrado_por_usuario_id] int NOT NULL,
    [fecha_modificacion] datetime2 NULL,
    [fecha_baja] datetime2 NULL,
    [motivo_baja] nvarchar(max) NULL,
    [dado_de_baja_por_usuario_id] int NULL,
    [modificado_por_usuario_id] int NULL,
    [criticidad] nvarchar(10) NULL,
    [activo_padre_id] int NULL,
    [propiedad] nvarchar(10) NOT NULL,
    [proveedor_alquiler_id] int NULL,
    [metodo_borrado] nvarchar(60) NULL,
    [certificado_borrado] nvarchar(100) NULL,
    [destino_final] nvarchar(60) NULL,
    [certificado_disposicion] nvarchar(100) NULL,
    CONSTRAINT [pk_activos] PRIMARY KEY ([id]),
    CONSTRAINT [fk_activos_activos_activo_padre_id] FOREIGN KEY ([activo_padre_id]) REFERENCES [inventario].[activos] ([id]) ON DELETE NO ACTION,
    CONSTRAINT [fk_activos_estados_activo_estado_id] FOREIGN KEY ([estado_id]) REFERENCES [inventario].[estados_activo] ([id]) ON DELETE NO ACTION,
    CONSTRAINT [fk_activos_marcas_marca_id] FOREIGN KEY ([marca_id]) REFERENCES [inventario].[marcas] ([id]) ON DELETE NO ACTION,
    CONSTRAINT [fk_activos_proveedores_proveedor_alquiler_id] FOREIGN KEY ([proveedor_alquiler_id]) REFERENCES [inventario].[proveedores] ([id]) ON DELETE NO ACTION,
    CONSTRAINT [fk_activos_tipos_activo_tipo_activo_id] FOREIGN KEY ([tipo_activo_id]) REFERENCES [inventario].[tipos_activo] ([id]) ON DELETE NO ACTION,
    CONSTRAINT [fk_activos_ubicaciones_ubicacion_id] FOREIGN KEY ([ubicacion_id]) REFERENCES [inventario].[ubicaciones] ([id]) ON DELETE NO ACTION,
    CONSTRAINT [fk_activos_usuario_dado_de_baja_por_usuario_id] FOREIGN KEY ([dado_de_baja_por_usuario_id]) REFERENCES [dbo].[Usuario] ([id]) ON DELETE NO ACTION,
    CONSTRAINT [fk_activos_usuario_modificado_por_usuario_id] FOREIGN KEY ([modificado_por_usuario_id]) REFERENCES [dbo].[Usuario] ([id]) ON DELETE NO ACTION,
    CONSTRAINT [fk_activos_usuario_registrado_por_usuario_id] FOREIGN KEY ([registrado_por_usuario_id]) REFERENCES [dbo].[Usuario] ([id]) ON DELETE NO ACTION
);

CREATE TABLE [inventario].[adquisiciones] (
    [id] int NOT NULL IDENTITY,
    [activo_id] int NOT NULL,
    [proveedor_id] int NULL,
    [fecha_compra] date NULL,
    [numero_factura] varchar(50) NULL,
    [numero_orden_compra] varchar(50) NULL,
    [valor_compra] decimal(18,2) NULL,
    [fecha_inicio_garantia] date NULL,
    [fecha_fin_garantia] date NULL,
    [observaciones] varchar(500) NULL,
    CONSTRAINT [pk_adquisiciones] PRIMARY KEY ([id]),
    CONSTRAINT [fk_adquisiciones_activos_activo_id] FOREIGN KEY ([activo_id]) REFERENCES [inventario].[activos] ([id]) ON DELETE NO ACTION,
    CONSTRAINT [fk_adquisiciones_proveedores_proveedor_id] FOREIGN KEY ([proveedor_id]) REFERENCES [inventario].[proveedores] ([id]) ON DELETE NO ACTION
);

CREATE TABLE [inventario].[asignaciones] (
    [id] int NOT NULL IDENTITY,
    [activo_id] int NOT NULL,
    [empleado_id] bigint NOT NULL,
    [fecha_asignacion] datetime2 NOT NULL,
    [fecha_devolucion] datetime2 NULL,
    [devuelto_por_usuario_id] int NULL,
    [observaciones] nvarchar(max) NULL,
    [observaciones_devolucion] nvarchar(max) NULL,
    CONSTRAINT [pk_asignaciones] PRIMARY KEY ([id]),
    CONSTRAINT [fk_asignaciones_activos_activo_id] FOREIGN KEY ([activo_id]) REFERENCES [inventario].[activos] ([id]) ON DELETE NO ACTION,
    CONSTRAINT [fk_asignaciones_empleados_empleado_id] FOREIGN KEY ([empleado_id]) REFERENCES [dbo].[Empleados] ([id_empleado]) ON DELETE NO ACTION,
    CONSTRAINT [fk_asignaciones_usuario_devuelto_por_usuario_id] FOREIGN KEY ([devuelto_por_usuario_id]) REFERENCES [dbo].[Usuario] ([id]) ON DELETE NO ACTION
);

CREATE TABLE [inventario].[caracteristicas_impresoras] (
    [activo_id] int NOT NULL,
    [tipo_impresion] nvarchar(50) NOT NULL,
    [tipo_color] nvarchar(30) NOT NULL,
    [funcion] nvarchar(30) NOT NULL,
    [velocidad_ppm] int NULL,
    [conectividad] nvarchar(200) NULL,
    [tamano_papel] nvarchar(100) NULL,
    [direccion_ip] nvarchar(45) NULL,
    CONSTRAINT [pk_caracteristicas_impresoras] PRIMARY KEY ([activo_id]),
    CONSTRAINT [fk_caracteristicas_impresoras_activos_activo_id] FOREIGN KEY ([activo_id]) REFERENCES [inventario].[activos] ([id]) ON DELETE NO ACTION
);

CREATE TABLE [inventario].[caracteristicas_monitores] (
    [activo_id] int NOT NULL,
    [tamano_pulgadas] decimal(5,2) NOT NULL,
    [resolucion] nvarchar(50) NOT NULL,
    [tipo_panel] nvarchar(30) NOT NULL,
    [frecuencia_hz] int NOT NULL,
    [puertos] nvarchar(200) NULL,
    CONSTRAINT [pk_caracteristicas_monitores] PRIMARY KEY ([activo_id]),
    CONSTRAINT [fk_caracteristicas_monitores_activos_activo_id] FOREIGN KEY ([activo_id]) REFERENCES [inventario].[activos] ([id]) ON DELETE NO ACTION
);

CREATE TABLE [inventario].[caracteristicas_perifericos] (
    [activo_id] int NOT NULL,
    [tipo_conexion] nvarchar(40) NOT NULL,
    [formato] nvarchar(20) NULL,
    [resolucion] nvarchar(20) NULL,
    [distribucion] nvarchar(40) NULL,
    [tipo_sensor] nvarchar(20) NULL,
    [tiene_microfono] bit NOT NULL,
    [cancelacion_ruido] bit NOT NULL,
    [teclado_numerico] bit NOT NULL,
    [ergonomico] bit NOT NULL,
    CONSTRAINT [pk_caracteristicas_perifericos] PRIMARY KEY ([activo_id]),
    CONSTRAINT [fk_caracteristicas_perifericos_activos_activo_id] FOREIGN KEY ([activo_id]) REFERENCES [inventario].[activos] ([id]) ON DELETE NO ACTION
);

CREATE TABLE [inventario].[caracteristicas_servidores] (
    [activo_id] int NOT NULL,
    [tipo_servidor] nvarchar(30) NOT NULL,
    [sistema_operativo] nvarchar(100) NOT NULL,
    [version_sistema_operativo] nvarchar(100) NULL,
    [procesador] nvarchar(150) NOT NULL,
    [ram_gb] int NULL,
    [capacidad_almacenamiento_gb] int NULL,
    [tipo_almacenamiento] nvarchar(30) NULL,
    [hipervisor] nvarchar(50) NULL,
    [funcion] nvarchar(150) NULL,
    [nombre_host] nvarchar(100) NULL,
    [direccion_ip] nvarchar(45) NULL,
    [direccion_mac] nvarchar(17) NULL,
    [arquitectura] nvarchar(20) NULL,
    CONSTRAINT [pk_caracteristicas_servidores] PRIMARY KEY ([activo_id]),
    CONSTRAINT [fk_caracteristicas_servidores_activos_activo_id] FOREIGN KEY ([activo_id]) REFERENCES [inventario].[activos] ([id]) ON DELETE NO ACTION
);

CREATE TABLE [inventario].[caracteristicas_tablets] (
    [activo_id] int NOT NULL,
    [sistema_operativo] nvarchar(50) NOT NULL,
    [version_sistema_operativo] nvarchar(50) NULL,
    [ram_gb] int NULL,
    [almacenamiento_gb] int NULL,
    [tamano_pulgadas] nvarchar(20) NULL,
    [resolucion] nvarchar(50) NULL,
    [imei] nvarchar(20) NULL,
    [numero_telefonico] nvarchar(30) NULL,
    [operador] nvarchar(100) NULL,
    [conectividad] nvarchar(200) NULL,
    CONSTRAINT [pk_caracteristicas_tablets] PRIMARY KEY ([activo_id]),
    CONSTRAINT [fk_caracteristicas_tablets_activos_activo_id] FOREIGN KEY ([activo_id]) REFERENCES [inventario].[activos] ([id]) ON DELETE NO ACTION
);

CREATE TABLE [inventario].[caracteristicas_telefonos] (
    [activo_id] int NOT NULL,
    [tipo_telefono] nvarchar(30) NOT NULL,
    [imei] nvarchar(20) NULL,
    [sistema_operativo] nvarchar(50) NOT NULL,
    [version_sistema_operativo] nvarchar(50) NULL,
    [ram_gb] int NULL,
    [almacenamiento_gb] int NULL,
    [numero_telefonico] nvarchar(30) NULL,
    [operador] nvarchar(100) NULL,
    [conectividad] nvarchar(200) NULL,
    CONSTRAINT [pk_caracteristicas_telefonos] PRIMARY KEY ([activo_id]),
    CONSTRAINT [fk_caracteristicas_telefonos_activos_activo_id] FOREIGN KEY ([activo_id]) REFERENCES [inventario].[activos] ([id]) ON DELETE NO ACTION
);

CREATE TABLE [inventario].[equipo_computo] (
    [activo_id] int NOT NULL,
    [sistema_operativo] nvarchar(100) NOT NULL,
    [version_sistema_operativo] nvarchar(50) NOT NULL,
    [procesador] nvarchar(150) NOT NULL,
    [ram_gb] int NOT NULL,
    [capacidad_almacenamiento_gb] int NOT NULL,
    [tipo_almacenamiento] nvarchar(30) NULL,
    [gpu] nvarchar(150) NOT NULL,
    [direccion_ip] nvarchar(45) NULL,
    [direccion_mac] nvarchar(17) NULL,
    [arquitectura] nvarchar(20) NULL,
    [nombre_host] nvarchar(63) NULL,
    [cifrado_disco] bit NOT NULL,
    [antivirus] nvarchar(100) NULL,
    CONSTRAINT [pk_equipo_computo] PRIMARY KEY ([activo_id]),
    CONSTRAINT [fk_equipo_computo_activos_activo_id] FOREIGN KEY ([activo_id]) REFERENCES [inventario].[activos] ([id]) ON DELETE NO ACTION
);

CREATE TABLE [inventario].[licencia_instalaciones] (
    [id] int NOT NULL IDENTITY,
    [licencia_id] int NOT NULL,
    [activo_id] int NULL,
    [empleado_id] bigint NULL,
    [fecha_asignacion] datetime2 NOT NULL,
    [fecha_liberacion] datetime2 NULL,
    [asignado_por_usuario_id] int NOT NULL,
    CONSTRAINT [pk_licencia_instalaciones] PRIMARY KEY ([id]),
    CONSTRAINT [fk_licencia_instalaciones_activos_activo_id] FOREIGN KEY ([activo_id]) REFERENCES [inventario].[activos] ([id]) ON DELETE NO ACTION,
    CONSTRAINT [fk_licencia_instalaciones_empleados_empleado_id] FOREIGN KEY ([empleado_id]) REFERENCES [dbo].[Empleados] ([id_empleado]) ON DELETE NO ACTION,
    CONSTRAINT [fk_licencia_instalaciones_licencias_licencia_id] FOREIGN KEY ([licencia_id]) REFERENCES [inventario].[licencias] ([id]) ON DELETE NO ACTION,
    CONSTRAINT [fk_licencia_instalaciones_usuario_asignado_por_usuario_id] FOREIGN KEY ([asignado_por_usuario_id]) REFERENCES [dbo].[Usuario] ([id]) ON DELETE NO ACTION
);

CREATE TABLE [inventario].[mantenimientos] (
    [id] int NOT NULL IDENTITY,
    [activo_id] int NOT NULL,
    [tipo] nvarchar(20) NOT NULL,
    [fecha] date NOT NULL,
    [realizado_por] nvarchar(150) NOT NULL,
    [proveedor_id] int NULL,
    [diagnostico] nvarchar(500) NULL,
    [trabajo_realizado] nvarchar(1000) NOT NULL,
    [costo] decimal(18,2) NULL,
    [proximo_mantenimiento] date NULL,
    [fecha_registro] datetime2 NOT NULL,
    [registrado_por_usuario_id] int NOT NULL,
    CONSTRAINT [pk_mantenimientos] PRIMARY KEY ([id]),
    CONSTRAINT [fk_mantenimientos_activos_activo_id] FOREIGN KEY ([activo_id]) REFERENCES [inventario].[activos] ([id]) ON DELETE NO ACTION,
    CONSTRAINT [fk_mantenimientos_proveedores_proveedor_id] FOREIGN KEY ([proveedor_id]) REFERENCES [inventario].[proveedores] ([id]) ON DELETE NO ACTION,
    CONSTRAINT [fk_mantenimientos_usuario_registrado_por_usuario_id] FOREIGN KEY ([registrado_por_usuario_id]) REFERENCES [dbo].[Usuario] ([id]) ON DELETE NO ACTION
);

CREATE TABLE [inventario].[servicios] (
    [id] int NOT NULL IDENTITY,
    [nombre] nvarchar(150) NOT NULL,
    [tipo] nvarchar(40) NOT NULL,
    [identificador] nvarchar(150) NULL,
    [proveedor_id] int NULL,
    [empleado_id] bigint NULL,
    [activo_id] int NULL,
    [costo] decimal(18,2) NULL,
    [periodicidad] nvarchar(20) NULL,
    [fecha_inicio] date NULL,
    [fecha_renovacion] date NULL,
    [renovacion_automatica] bit NOT NULL,
    [activo] bit NOT NULL,
    [observaciones] nvarchar(500) NULL,
    CONSTRAINT [pk_servicios] PRIMARY KEY ([id]),
    CONSTRAINT [fk_servicios_activos_activo_id] FOREIGN KEY ([activo_id]) REFERENCES [inventario].[activos] ([id]) ON DELETE NO ACTION,
    CONSTRAINT [fk_servicios_empleados_empleado_id] FOREIGN KEY ([empleado_id]) REFERENCES [dbo].[Empleados] ([id_empleado]) ON DELETE NO ACTION,
    CONSTRAINT [fk_servicios_proveedores_proveedor_id] FOREIGN KEY ([proveedor_id]) REFERENCES [inventario].[proveedores] ([id]) ON DELETE NO ACTION
);

CREATE TABLE [inventario].[tickets] (
    [id] int NOT NULL IDENTITY,
    [titulo] nvarchar(150) NOT NULL,
    [descripcion] nvarchar(2000) NOT NULL,
    [tipo] nvarchar(20) NOT NULL,
    [categoria] nvarchar(30) NOT NULL,
    [prioridad] nvarchar(10) NOT NULL,
    [estado] nvarchar(30) NOT NULL,
    [origen] nvarchar(10) NOT NULL,
    [empleado_id] bigint NULL,
    [activo_id] int NULL,
    [proveedor_id] int NULL,
    [responsable_usuario_id] int NULL,
    [caso_proveedor] nvarchar(50) NULL,
    [solucion] nvarchar(2000) NULL,
    [fecha_reporte] datetime2 NOT NULL,
    [fecha_solucion] datetime2 NULL,
    [registrado_por_usuario_id] int NOT NULL,
    CONSTRAINT [pk_tickets] PRIMARY KEY ([id]),
    CONSTRAINT [fk_tickets_activos_activo_id] FOREIGN KEY ([activo_id]) REFERENCES [inventario].[activos] ([id]) ON DELETE NO ACTION,
    CONSTRAINT [fk_tickets_empleados_empleado_id] FOREIGN KEY ([empleado_id]) REFERENCES [dbo].[Empleados] ([id_empleado]) ON DELETE NO ACTION,
    CONSTRAINT [fk_tickets_proveedores_proveedor_id] FOREIGN KEY ([proveedor_id]) REFERENCES [inventario].[proveedores] ([id]) ON DELETE NO ACTION,
    CONSTRAINT [fk_tickets_usuario_registrado_por_usuario_id] FOREIGN KEY ([registrado_por_usuario_id]) REFERENCES [dbo].[Usuario] ([id]) ON DELETE NO ACTION,
    CONSTRAINT [fk_tickets_usuario_responsable_usuario_id] FOREIGN KEY ([responsable_usuario_id]) REFERENCES [dbo].[Usuario] ([id]) ON DELETE NO ACTION
);

CREATE TABLE [inventario].[ticket_seguimientos] (
    [id] int NOT NULL IDENTITY,
    [ticket_id] int NOT NULL,
    [fecha] datetime2 NOT NULL,
    [usuario_id] int NOT NULL,
    [nota] nvarchar(2000) NOT NULL,
    [es_interna] bit NOT NULL,
    [estado_anterior] nvarchar(30) NULL,
    [estado_nuevo] nvarchar(30) NULL,
    CONSTRAINT [pk_ticket_seguimientos] PRIMARY KEY ([id]),
    CONSTRAINT [fk_ticket_seguimientos_tickets_ticket_id] FOREIGN KEY ([ticket_id]) REFERENCES [inventario].[tickets] ([id]) ON DELETE CASCADE,
    CONSTRAINT [fk_ticket_seguimientos_usuario_usuario_id] FOREIGN KEY ([usuario_id]) REFERENCES [dbo].[Usuario] ([id]) ON DELETE NO ACTION
);

IF EXISTS (SELECT * FROM [sys].[identity_columns] WHERE [name] IN (N'id', N'nombre') AND [object_id] = OBJECT_ID(N'[inventario].[estados_activo]'))
    SET IDENTITY_INSERT [inventario].[estados_activo] ON;
INSERT INTO [inventario].[estados_activo] ([id], [nombre])
VALUES (1, 'Activo'),
(2, 'En mantenimiento'),
(3, 'En reparación'),
(4, 'Dado de baja'),
(5, 'En préstamo'),
(6, 'Extraviado');
IF EXISTS (SELECT * FROM [sys].[identity_columns] WHERE [name] IN (N'id', N'nombre') AND [object_id] = OBJECT_ID(N'[inventario].[estados_activo]'))
    SET IDENTITY_INSERT [inventario].[estados_activo] OFF;

IF EXISTS (SELECT * FROM [sys].[identity_columns] WHERE [name] IN (N'id', N'activo', N'nombre') AND [object_id] = OBJECT_ID(N'[inventario].[marcas]'))
    SET IDENTITY_INSERT [inventario].[marcas] ON;
INSERT INTO [inventario].[marcas] ([id], [activo], [nombre])
VALUES (1, CAST(1 AS bit), 'HP'),
(2, CAST(1 AS bit), 'Dell'),
(3, CAST(1 AS bit), 'Lenovo'),
(4, CAST(1 AS bit), 'Acer'),
(5, CAST(1 AS bit), 'Asus'),
(6, CAST(1 AS bit), 'Apple'),
(7, CAST(1 AS bit), 'Samsung'),
(8, CAST(1 AS bit), 'Epson'),
(9, CAST(1 AS bit), 'Canon'),
(10, CAST(1 AS bit), 'Cisco'),
(11, CAST(1 AS bit), 'TP-Link'),
(12, CAST(1 AS bit), 'Ricoh');
IF EXISTS (SELECT * FROM [sys].[identity_columns] WHERE [name] IN (N'id', N'activo', N'nombre') AND [object_id] = OBJECT_ID(N'[inventario].[marcas]'))
    SET IDENTITY_INSERT [inventario].[marcas] OFF;

IF EXISTS (SELECT * FROM [sys].[identity_columns] WHERE [name] IN (N'id', N'descripcion', N'nombre', N'prefijo', N'vida_util_meses') AND [object_id] = OBJECT_ID(N'[inventario].[tipos_activo]'))
    SET IDENTITY_INSERT [inventario].[tipos_activo] ON;
INSERT INTO [inventario].[tipos_activo] ([id], [descripcion], [nombre], [prefijo], [vida_util_meses])
VALUES (1, 'Equipo de cómputo', 'Computador', NULL, 60),
(2, 'Monitor o pantalla', 'Monitor', NULL, 60),
(3, 'Equipo de impresión', 'Impresora', NULL, 60),
(4, 'Teléfono corporativo', 'Teléfono', NULL, 36),
(5, 'Dispositivo tipo tablet', 'Tablet', NULL, 36),
(6, 'Servidor físico o virtual', 'Servidor', NULL, 60),
(7, 'Switch', 'Switch', NULL, 60),
(8, 'Cámara de seguridad', 'Cámara', NULL, 60),
(9, 'Parlantes, base para portátil, lector, etc.', 'Otro periférico', NULL, 36),
(10, 'Diadema o audífonos con micrófono', 'Diadema', NULL, 24),
(11, 'Cámara web', 'Webcam', NULL, 36),
(12, 'Teclado', 'Teclado', NULL, 36),
(13, 'Mouse', 'Mouse', NULL, 24);
IF EXISTS (SELECT * FROM [sys].[identity_columns] WHERE [name] IN (N'id', N'descripcion', N'nombre', N'prefijo', N'vida_util_meses') AND [object_id] = OBJECT_ID(N'[inventario].[tipos_activo]'))
    SET IDENTITY_INSERT [inventario].[tipos_activo] OFF;

CREATE INDEX [ix_activos_activo_padre_id] ON [inventario].[activos] ([activo_padre_id]);

CREATE UNIQUE INDEX [ix_activos_codigo_activo] ON [inventario].[activos] ([codigo_activo]);

CREATE INDEX [ix_activos_dado_de_baja_por_usuario_id] ON [inventario].[activos] ([dado_de_baja_por_usuario_id]);

CREATE INDEX [ix_activos_estado_id] ON [inventario].[activos] ([estado_id]);

CREATE INDEX [ix_activos_marca_id] ON [inventario].[activos] ([marca_id]);

CREATE INDEX [ix_activos_modificado_por_usuario_id] ON [inventario].[activos] ([modificado_por_usuario_id]);

CREATE INDEX [ix_activos_proveedor_alquiler_id] ON [inventario].[activos] ([proveedor_alquiler_id]);

CREATE INDEX [ix_activos_registrado_por_usuario_id] ON [inventario].[activos] ([registrado_por_usuario_id]);

CREATE INDEX [ix_activos_tipo_activo_id] ON [inventario].[activos] ([tipo_activo_id]);

CREATE INDEX [ix_activos_ubicacion_id] ON [inventario].[activos] ([ubicacion_id]);

CREATE UNIQUE INDEX [ix_adquisiciones_activo_id] ON [inventario].[adquisiciones] ([activo_id]);

CREATE INDEX [ix_adquisiciones_proveedor_id] ON [inventario].[adquisiciones] ([proveedor_id]);

CREATE INDEX [ix_asignaciones_activo_id] ON [inventario].[asignaciones] ([activo_id]);

CREATE INDEX [ix_asignaciones_devuelto_por_usuario_id] ON [inventario].[asignaciones] ([devuelto_por_usuario_id]);

CREATE INDEX [ix_asignaciones_empleado_id] ON [inventario].[asignaciones] ([empleado_id]);

CREATE INDEX [ix_auditoria_usuario_id] ON [inventario].[auditoria] ([usuario_id]);

CREATE UNIQUE INDEX [ix_estados_activo_nombre] ON [inventario].[estados_activo] ([nombre]);

CREATE INDEX [ix_licencia_instalaciones_activo_id] ON [inventario].[licencia_instalaciones] ([activo_id]);

CREATE INDEX [ix_licencia_instalaciones_asignado_por_usuario_id] ON [inventario].[licencia_instalaciones] ([asignado_por_usuario_id]);

CREATE INDEX [ix_licencia_instalaciones_empleado_id] ON [inventario].[licencia_instalaciones] ([empleado_id]);

CREATE INDEX [ix_licencia_instalaciones_licencia_id] ON [inventario].[licencia_instalaciones] ([licencia_id]);

CREATE INDEX [ix_licencias_proveedor_id] ON [inventario].[licencias] ([proveedor_id]);

CREATE INDEX [ix_mantenimientos_activo_id] ON [inventario].[mantenimientos] ([activo_id]);

CREATE INDEX [ix_mantenimientos_proveedor_id] ON [inventario].[mantenimientos] ([proveedor_id]);

CREATE INDEX [ix_mantenimientos_registrado_por_usuario_id] ON [inventario].[mantenimientos] ([registrado_por_usuario_id]);

CREATE UNIQUE INDEX [ix_marcas_nombre] ON [inventario].[marcas] ([nombre]);

CREATE INDEX [ix_servicios_activo_id] ON [inventario].[servicios] ([activo_id]);

CREATE INDEX [ix_servicios_empleado_id] ON [inventario].[servicios] ([empleado_id]);

CREATE INDEX [ix_servicios_proveedor_id] ON [inventario].[servicios] ([proveedor_id]);

CREATE INDEX [ix_ticket_seguimientos_ticket_id] ON [inventario].[ticket_seguimientos] ([ticket_id]);

CREATE INDEX [ix_ticket_seguimientos_usuario_id] ON [inventario].[ticket_seguimientos] ([usuario_id]);

CREATE INDEX [ix_tickets_activo_id] ON [inventario].[tickets] ([activo_id]);

CREATE INDEX [ix_tickets_empleado_id] ON [inventario].[tickets] ([empleado_id]);

CREATE INDEX [ix_tickets_estado] ON [inventario].[tickets] ([estado]);

CREATE INDEX [ix_tickets_proveedor_id] ON [inventario].[tickets] ([proveedor_id]);

CREATE INDEX [ix_tickets_registrado_por_usuario_id] ON [inventario].[tickets] ([registrado_por_usuario_id]);

CREATE INDEX [ix_tickets_responsable_usuario_id] ON [inventario].[tickets] ([responsable_usuario_id]);

CREATE UNIQUE INDEX [ix_tipos_activo_nombre] ON [inventario].[tipos_activo] ([nombre]);

CREATE UNIQUE INDEX [ix_ubicaciones_nombre] ON [inventario].[ubicaciones] ([nombre]);

INSERT INTO [inventario].[__EFMigrationsHistory] ([MigrationId], [ProductVersion])
VALUES (N'20261127113627_Inicial', N'10.0.12');

GO
