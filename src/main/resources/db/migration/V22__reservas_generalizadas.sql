-- ==============================================================================
-- MIGRACIÓN V22: Reservas en cualquier bodega, de líneas de pedido y de órdenes de producción
--
-- Reserva_Inventario guarda dos clases de reserva, siempre con su bodega (nunca una bodega fija):
--   - De una línea de pedido (pedido_detalle_id): producto terminado. Una sola por línea, en una sola bodega; por
--     defecto 1P004 (nacional) o 1P003 (internacional) según el tipo de alistamiento de la línea, pero elegible.
--     Puede ser parcial.
--   - De un producto de una orden de producción (orden_produccion_producto_id): un componente de su lista de
--     materiales, en la bodega de donde la lista lo consume. Todo o nada: se reserva lo que piden las piezas en
--     proceso o no se reserva. Una por producto, componente y bodega. Las órdenes reservan por orden de llegada.
-- Exactamente una de las dos referencias va llena.
-- ==============================================================================

ALTER TABLE Reserva_Inventario DROP CONSTRAINT UQ_RI_Detalle;
GO

ALTER TABLE Reserva_Inventario ALTER COLUMN pedido_detalle_id BIGINT NULL;
ALTER TABLE Reserva_Inventario ADD orden_produccion_producto_id BIGINT NULL
    CONSTRAINT FK_RI_OrdenProducto FOREIGN KEY REFERENCES Orden_Produccion_Producto(id);
GO

ALTER TABLE Reserva_Inventario ADD CONSTRAINT CK_RI_Origen CHECK (
    (pedido_detalle_id IS NOT NULL AND orden_produccion_producto_id IS NULL)
    OR (pedido_detalle_id IS NULL AND orden_produccion_producto_id IS NOT NULL));

CREATE UNIQUE INDEX UX_RI_Detalle ON Reserva_Inventario(pedido_detalle_id) WHERE pedido_detalle_id IS NOT NULL;
CREATE UNIQUE INDEX UX_RI_OrdenProducto ON Reserva_Inventario(orden_produccion_producto_id, item_id, bodega_id)
    WHERE orden_produccion_producto_id IS NOT NULL;

UPDATE Permiso SET descripcion = 'Comprometer y liberar inventario para pedidos y órdenes de producción'
WHERE codigo = 'inventario:reservar';
