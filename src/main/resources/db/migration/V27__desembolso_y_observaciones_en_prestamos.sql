/* =====================================================================
   V26__desembolso_y_observaciones_en_prestamos.sql
   =====================================================================
   Va después de V25__comentario_en_pagos.sql. Solo toca el módulo de
   Ahorro y Préstamo (prestamos.Prestamos): nada de pedidos ni de inventario.

   Agrega a prestamos.Prestamos:
   - fecha_desembolso: cuándo se le entregó la plata. Vacía = el préstamo
     está aprobado (con sus cuotas, y se cobra como cualquier otro) pero
     pendiente de desembolso; el botón "Desembolsado" la llena. Los préstamos
     que ya existen se dan por desembolsados el día en que se crearon.
   - observaciones: notas del préstamo (también salen en el reporte de
     retirados).

   Prestamos tiene historial (SYSTEM_VERSIONING): SQL Server agrega las
   mismas columnas a prestamos.Prestamos_Historial; no hay que apagarlo.

   La versión de la app que sale con este cambio no arranca sin las
   columnas: primero se corre esta migración y después se actualiza la app.
   La versión anterior de la app sigue funcionando con las columnas puestas.
   Se puede correr dos veces sin daño.
   ===================================================================== */

-- sqlcmd las trae apagadas, y Prestamos tiene un índice filtrado: sin ellas el UPDATE falla (Msg 1934).
SET ANSI_NULLS ON;
SET QUOTED_IDENTIFIER ON;
GO

IF COL_LENGTH('prestamos.Prestamos', 'fecha_desembolso') IS NULL
    ALTER TABLE prestamos.Prestamos ADD fecha_desembolso DATETIME NULL
        CONSTRAINT DF_PRESTAMOS_FECHA_DESEMBOLSO DEFAULT GETDATE();
GO

IF COL_LENGTH('prestamos.Prestamos', 'observaciones') IS NULL
    ALTER TABLE prestamos.Prestamos ADD observaciones VARCHAR(500) NULL;
GO

-- Los que ya existen: desembolsados el día en que se crearon. Solo la primera vez
-- (después, una fecha vacía es un préstamo pendiente de desembolso de verdad).
IF NOT EXISTS (SELECT 1 FROM prestamos.Prestamos WHERE fecha_desembolso IS NOT NULL)
    UPDATE prestamos.Prestamos SET fecha_desembolso = created_at WHERE fecha_desembolso IS NULL;
GO
