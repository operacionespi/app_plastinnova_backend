-- ==============================================================================
-- MIGRACIÓN V20: Fábricas, sus procesos y la fábrica de cada paso de las rutas
--
-- Bodega.tipo: ALMACEN (guarda materiales y semiterminados: 1A…, 1B…), FABRICA (produce: 1F…, 1I… y los alistamientos
--   1P001, 1P002, 1P005) o PRODUCTO_TERMINADO (1P003 internacional, 1P004 nacional). Las bodegas nuevas de la carga
--   CSV toman el tipo por su prefijo; después se cambia desde la app y la carga no lo sobrescribe.
-- Fabrica_Proceso: procesos (etapas del catálogo de líneas) que hace cada fábrica. Varias fábricas pueden hacer el
--   mismo proceso.
-- Ruta_Produccion_Etapa.fabrica_id: fábrica que hace el paso. fabrica_internacional_id: la que lo hace cuando el
--   producto es para pedidos internacionales (NULL = la misma); así el alistamiento va a 1P002 (nacional) o 1P001
--   (internacional) con la misma ruta. Las rutas anteriores quedan sin fábrica hasta que se editen.
-- ==============================================================================

ALTER TABLE Bodega ADD tipo NVARCHAR(20) NOT NULL CONSTRAINT DF_Bodega_Tipo DEFAULT 'ALMACEN'
    CONSTRAINT CK_Bodega_Tipo CHECK (tipo IN ('ALMACEN', 'FABRICA', 'PRODUCTO_TERMINADO'));
GO

UPDATE Bodega SET tipo = 'FABRICA' WHERE codigo LIKE '1F%' OR codigo LIKE '1I%' OR codigo LIKE '1P%';
UPDATE Bodega SET tipo = 'PRODUCTO_TERMINADO' WHERE codigo IN ('1P003', '1P004');

CREATE TABLE Fabrica_Proceso (
    bodega_id INT NOT NULL,
    etapa_id  INT NOT NULL,
    CONSTRAINT PK_Fabrica_Proceso PRIMARY KEY (bodega_id, etapa_id),
    CONSTRAINT FK_FP_Bodega FOREIGN KEY (bodega_id) REFERENCES Bodega(id),
    CONSTRAINT FK_FP_Etapa  FOREIGN KEY (etapa_id)  REFERENCES Estado_Detalle(id)
);
CREATE INDEX IX_FP_Etapa ON Fabrica_Proceso(etapa_id);

ALTER TABLE Ruta_Produccion_Etapa ADD
    fabrica_id               INT NULL CONSTRAINT FK_RPE_Fabrica FOREIGN KEY REFERENCES Bodega(id),
    fabrica_internacional_id INT NULL CONSTRAINT FK_RPE_FabricaInt FOREIGN KEY REFERENCES Bodega(id);
