-- ==============================================================================
-- MIGRACIÓN V29: Rol ALMACENISTA y bodegas por usuario
--
-- (V25 y V27 son del módulo de Ahorro y Préstamo que comparte esta base.)
--
-- ALMACENISTA despacha las solicitudes de material de sus almacenes y consulta el inventario y las órdenes.
--
-- Usuario_Bodega: los almacenes y fábricas que atiende cada usuario. Con bodegas asignadas, la bandeja de solicitudes
-- muestra solo las que salen de ellas o llegan a ellas; despacha solo si el almacén de origen es suyo y confirma la
-- recepción solo si la fábrica es suya. Sin bodegas ve y opera todas, salvo el ALMACENISTA, que no ve ninguna.
-- Los movimientos manuales de inventario no se limitan por bodega.
-- ==============================================================================

INSERT INTO Rol (codigo, descripcion) VALUES
    ('ALMACENISTA', 'Almacenista: despacha las solicitudes de material de sus almacenes y consulta inventario y órdenes');

INSERT INTO Rol_Permiso (rol_id, permiso_id)
SELECT r.id, p.id FROM Rol r CROSS JOIN Permiso p
WHERE r.codigo = 'ALMACENISTA'
  AND p.codigo IN ('solicitud:despachar', 'inventario:ver', 'inventario:mover', 'material:ver', 'produccion:ver');

CREATE TABLE Usuario_Bodega (
    usuario_id INT NOT NULL,
    bodega_id  INT NOT NULL,
    CONSTRAINT PK_Usuario_Bodega PRIMARY KEY (usuario_id, bodega_id),
    CONSTRAINT FK_UB_Usuario FOREIGN KEY (usuario_id) REFERENCES Usuario(id) ON DELETE CASCADE,
    CONSTRAINT FK_UB_Bodega  FOREIGN KEY (bodega_id)  REFERENCES Bodega(id)
);

CREATE INDEX IX_UB_Bodega ON Usuario_Bodega(bodega_id);
