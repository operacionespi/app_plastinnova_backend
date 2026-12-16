-- ==============================================================================
-- MIGRACIÓN V28: Solicitudes de material a los almacenes
--
-- (V25 y V27 son del módulo de Ahorro y Préstamo que comparte esta base.)
--
-- Una orden de producción pide a los almacenes los componentes que tiene reservados, con el botón «Solicitar
-- material» (también si está programada). Sale una solicitud por almacén de origen (la bodega de donde la lista de
-- materiales consume el componente) y fábrica de destino (la del primer paso de la ruta del producto; la internacional
-- si el producto es para pedidos internacionales). Estados:
--   - PENDIENTE: por despachar.
--   - DESPACHADA: el almacén la despachó completa. Cada línea se trasladó del almacén al slot de recepción de la
--     fábrica y la reserva de la orden pasó a la bodega de la fábrica.
--   - RECIBIDA: la fábrica confirmó que le llegó (sin movimiento de inventario).
--   - ANULADA: se anuló pendiente (a mano, al liberar los componentes o al cerrarse la orden).
--
-- Los componentes ya no se consumen al llegar las piezas al almacén: se consumen en la fábrica del primer paso cuando
-- este entrega las piezas al siguiente proceso (o al almacén si es el único) o las da de baja.
-- Orden_Produccion_Producto.piezas_consumidas lleva la cuenta, para no consumir otra vez las piezas devueltas al primer
-- paso. Lo recibido y dado de baja antes de esta versión ya consumió sus componentes.
-- ==============================================================================

CREATE SEQUENCE Seq_Solicitud_Material AS BIGINT START WITH 1 INCREMENT BY 1;

CREATE TABLE Solicitud_Material (
    id                  BIGINT IDENTITY(1,1) PRIMARY KEY,
    numero              NVARCHAR(20)  NOT NULL CONSTRAINT UQ_SM_Numero UNIQUE,
    orden_produccion_id BIGINT        NOT NULL CONSTRAINT FK_SM_Orden FOREIGN KEY REFERENCES Orden_Produccion(id),
    bodega_origen_id    INT           NOT NULL CONSTRAINT FK_SM_Origen FOREIGN KEY REFERENCES Bodega(id),
    fabrica_id          INT           NOT NULL CONSTRAINT FK_SM_Fabrica FOREIGN KEY REFERENCES Bodega(id),
    estado              NVARCHAR(20)  NOT NULL CONSTRAINT DF_SM_Estado DEFAULT 'PENDIENTE'
        CONSTRAINT CK_SM_Estado CHECK (estado IN ('PENDIENTE', 'DESPACHADA', 'RECIBIDA', 'ANULADA')),
    usuario_creacion    NVARCHAR(150) NOT NULL,
    fecha_creacion      DATETIME2     NOT NULL,
    usuario_despacho    NVARCHAR(150) NULL,
    fecha_despacho      DATETIME2     NULL,
    usuario_recepcion   NVARCHAR(150) NULL,
    fecha_recepcion     DATETIME2     NULL,
    usuario_anulacion   NVARCHAR(150) NULL,
    fecha_anulacion     DATETIME2     NULL,
    motivo_anulacion    NVARCHAR(500) NULL,
    version             BIGINT        NOT NULL CONSTRAINT DF_SM_Version DEFAULT 0
);
CREATE INDEX IX_SM_Orden ON Solicitud_Material(orden_produccion_id);
CREATE INDEX IX_SM_Estado ON Solicitud_Material(estado, fecha_creacion);

CREATE TABLE Solicitud_Material_Linea (
    id                           BIGINT IDENTITY(1,1) PRIMARY KEY,
    solicitud_id                 BIGINT         NOT NULL,
    orden_produccion_producto_id BIGINT         NOT NULL,
    item_id                      INT            NOT NULL,
    cantidad                     DECIMAL(18, 6) NOT NULL,
    -- Al despachar: lo que seguía reservado por el producto en el almacén (puede ser menos si la orden bajó)
    cantidad_despachada          DECIMAL(18, 6) NULL,
    CONSTRAINT FK_SML_Solicitud FOREIGN KEY (solicitud_id) REFERENCES Solicitud_Material(id),
    CONSTRAINT FK_SML_Producto  FOREIGN KEY (orden_produccion_producto_id) REFERENCES Orden_Produccion_Producto(id),
    CONSTRAINT FK_SML_Item      FOREIGN KEY (item_id) REFERENCES Item(id),
    CONSTRAINT UQ_SML_Linea UNIQUE (solicitud_id, orden_produccion_producto_id, item_id),
    CONSTRAINT CK_SML_Cantidad CHECK (cantidad > 0)
);
CREATE INDEX IX_SML_Producto ON Solicitud_Material_Linea(orden_produccion_producto_id);

-- El traslado de un despacho queda ligado a su solicitud
ALTER TABLE Movimiento_Inventario ADD
    solicitud_material_id BIGINT NULL CONSTRAINT FK_MI_Solicitud FOREIGN KEY REFERENCES Solicitud_Material(id);

ALTER TABLE Orden_Produccion_Producto ADD
    piezas_consumidas INT NOT NULL CONSTRAINT DF_OPP_PiezasConsumidas DEFAULT 0;
GO

CREATE INDEX IX_MI_Solicitud ON Movimiento_Inventario(solicitud_material_id) WHERE solicitud_material_id IS NOT NULL;

UPDATE Orden_Produccion_Producto SET piezas_consumidas = cantidad_recibida + cantidad_baja;

INSERT INTO Permiso (codigo, descripcion) VALUES
    ('solicitud:despachar', 'Despachar las solicitudes de material: trasladan los componentes del almacén a la fábrica'),
    ('solicitud:recibir',   'Confirmar que el material de una solicitud llegó a la fábrica');

INSERT INTO Rol_Permiso (rol_id, permiso_id)
SELECT r.id, p.id FROM Rol r CROSS JOIN Permiso p
WHERE (r.codigo IN ('ADMIN', 'COORDINADOR', 'SUPERVISOR') AND p.codigo = 'solicitud:despachar')
   OR (r.codigo IN ('ADMIN', 'COORDINADOR', 'SUPERVISOR', 'OPERADOR') AND p.codigo = 'solicitud:recibir');
