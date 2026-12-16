/* =====================================================================
   V25__comentario_en_pagos.sql
   =====================================================================
   Va después de V23__modulo_ahorro_prestamo_e_inventario.sql, que NO se
   modifica (Flyway revisa su checksum). No depende de la
   V24, pero conviene correrlas en orden: si esta se corre primero, Flyway
   rechaza después la V24 (queda por debajo de la última aplicada), salvo
   con outOfOrder=true.

   Agrega prestamos.Pagos.comentario: la observación, opcional, que se
   escribe al registrar el pago de un préstamo. Solo toca el módulo de
   Ahorro y Préstamo: nada de pedidos ni de inventario.

   Pagos tiene historial (SYSTEM_VERSIONING): SQL Server agrega la misma
   columna a prestamos.Pagos_Historial; no hay que apagarlo. Es NULL y sin
   valor por defecto, así que los pagos que ya existen quedan igual.

   La versión de la app que sale con este cambio no arranca sin la
   columna: primero se corre esta migración y después se actualiza la app.
   La versión anterior de la app sigue funcionando con la columna puesta.
   ===================================================================== */

ALTER TABLE prestamos.Pagos ADD comentario VARCHAR(500) NULL;
GO
