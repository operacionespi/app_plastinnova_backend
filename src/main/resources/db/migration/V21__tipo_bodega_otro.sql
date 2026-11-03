-- ==============================================================================
-- MIGRACIÓN V21: Tipo de bodega OTRO (indirectas)
--
-- OTRO: bodegas indirectas (mantenimiento, áreas de apoyo…) que se usan para asignar centros de costo y no entran al
--   flujo de producción. Es el tipo por defecto: la carga CSV deja en OTRO los códigos que no son 1A/1B (almacén),
--   1F/1P (fábrica) ni 1P003/1P004 (producto terminado).
-- Las áreas internas 1I… pasan a OTRO, salvo las que ya tengan procesos o pasos de rutas asignados en la app.
-- ==============================================================================

ALTER TABLE Bodega DROP CONSTRAINT CK_Bodega_Tipo;
ALTER TABLE Bodega DROP CONSTRAINT DF_Bodega_Tipo;
GO

ALTER TABLE Bodega ADD CONSTRAINT CK_Bodega_Tipo
    CHECK (tipo IN ('ALMACEN', 'FABRICA', 'PRODUCTO_TERMINADO', 'OTRO'));
ALTER TABLE Bodega ADD CONSTRAINT DF_Bodega_Tipo DEFAULT 'OTRO' FOR tipo;
GO

UPDATE b SET tipo = 'OTRO'
FROM Bodega b
WHERE b.codigo LIKE '1I%' AND b.tipo = 'FABRICA'
  AND NOT EXISTS (SELECT 1 FROM Fabrica_Proceso fp WHERE fp.bodega_id = b.id)
  AND NOT EXISTS (SELECT 1 FROM Ruta_Produccion_Etapa e WHERE e.fabrica_id = b.id OR e.fabrica_internacional_id = b.id);
