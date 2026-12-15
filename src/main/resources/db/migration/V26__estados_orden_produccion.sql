-- ==============================================================================
-- MIGRACIÓN V26: Estados de la orden de producción
--
-- (V23, V24 y V25 son de los módulos de Ahorro y Préstamo e Inventario de Activos que comparten esta base.)
--
-- ABIERTA se parte en dos:
--   - PROGRAMADA: recién creada. Se edita, reserva y libera componentes; no admite entregas entre procesos.
--   - EN_PRODUCCION: con el botón «Iniciar producción», solo si todos sus componentes están reservados. Admite
--     entregas; no libera componentes y no vuelve a PROGRAMADA.
-- Después siguen TERMINADA y ANULADA como antes.
--
-- Las órdenes ABIERTA que ya tienen entregas pasan a EN_PRODUCCION; las demás, a PROGRAMADA.
-- El historial gana el tipo INICIO_PRODUCCION.
-- ==============================================================================

ALTER TABLE Orden_Produccion DROP CONSTRAINT CK_OP_Estado;
ALTER TABLE Orden_Produccion DROP CONSTRAINT DF_OP_Estado;
GO

UPDATE o SET estado = CASE
        WHEN EXISTS (SELECT 1 FROM Entrega_Proceso e
                     JOIN Orden_Produccion_Producto p ON p.id = e.orden_producto_id
                     WHERE p.orden_produccion_id = o.id) THEN 'EN_PRODUCCION'
        ELSE 'PROGRAMADA' END
FROM Orden_Produccion o
WHERE o.estado = 'ABIERTA';

ALTER TABLE Orden_Produccion ADD CONSTRAINT DF_OP_Estado DEFAULT 'PROGRAMADA' FOR estado;
ALTER TABLE Orden_Produccion ADD CONSTRAINT CK_OP_Estado
    CHECK (estado IN ('PROGRAMADA', 'EN_PRODUCCION', 'TERMINADA', 'ANULADA'));

ALTER TABLE Historial_Orden_Produccion DROP CONSTRAINT CK_HOP_Tipo;
ALTER TABLE Historial_Orden_Produccion ADD CONSTRAINT CK_HOP_Tipo
    CHECK (tipo IN ('CREACION', 'CAMBIO_ETAPA', 'EDICION', 'INICIO_PRODUCCION', 'ANULACION'));
