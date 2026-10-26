-- ==============================================================================
-- MIGRACIÓN V19: Estado de pedido Solicitado
--
-- Solo las líneas de pedidos en Solicitado entran a una orden de producción (app.produccion.estado-pedido-para-orden).
-- Se crea si el catálogo aún no lo tiene (en desarrollo ya se había creado desde la aplicación), entre Creado y
-- En alistamiento, con sus transiciones; Creado ya no pasa directo a En alistamiento.
-- ==============================================================================

IF NOT EXISTS (SELECT 1 FROM Estado_Pedido WHERE codigo = 'SOLICITADO')
    INSERT INTO Estado_Pedido (codigo, nombre, descripcion, orden_logico, color, es_inicial, es_final) VALUES
        ('SOLICITADO', 'Solicitado', 'Pedido aprobado para producción: sus líneas pueden entrar a órdenes de producción',
         15, '#1E88E5', 0, 0);

INSERT INTO Transicion_Estado_Pedido (estado_origen_id, estado_destino_id)
SELECT o.id, d.id
FROM (VALUES ('CREADO', 'SOLICITADO'), ('SOLICITADO', 'EN_ALISTAMIENTO')) AS t(origen, destino)
JOIN Estado_Pedido o ON o.codigo = t.origen
JOIN Estado_Pedido d ON d.codigo = t.destino
WHERE NOT EXISTS (SELECT 1 FROM Transicion_Estado_Pedido x WHERE x.estado_origen_id = o.id AND x.estado_destino_id = d.id);

-- Como en desarrollo: todo pedido pasa por Solicitado antes de alistarse
DELETE t FROM Transicion_Estado_Pedido t
JOIN Estado_Pedido o ON o.id = t.estado_origen_id
JOIN Estado_Pedido d ON d.id = t.estado_destino_id
WHERE o.codigo = 'CREADO' AND d.codigo = 'EN_ALISTAMIENTO';
