package co.com.plast_innova.app_plastinnova_backend.modules.material.domain;

/** Para qué sirve la bodega en el flujo de producción. */
public enum TipoBodega {
    /** Guarda materias primas y semiterminados; atiende las solicitudes de material de las fábricas. */
    ALMACEN,
    /** Produce: recibe los materiales de los almacenes y hace los procesos de las rutas. */
    FABRICA,
    /** Producto terminado listo para despachar a los clientes. */
    PRODUCTO_TERMINADO,
    /** Indirecta (mantenimiento, áreas de apoyo…): se usa para asignar centros de costo; no entra al flujo de producción. */
    OTRO;

    /**
     * Tipo de una bodega nueva de la carga CSV, por su código (el mismo criterio de las migraciones V20 y V21): 1P003 y
     * 1P004 despachan producto terminado; 1F (fábricas) y el resto de 1P (alistamiento) producen; 1A y 1B almacenan; el
     * resto (1I áreas internas y prefijos desconocidos) es indirecto.
     */
    public static TipoBodega porCodigo(String codigo) {
        String prefijo = codigo.strip().toUpperCase();
        if (prefijo.equals("1P003") || prefijo.equals("1P004")) {
            return PRODUCTO_TERMINADO;
        }
        if (prefijo.startsWith("1F") || prefijo.startsWith("1P")) {
            return FABRICA;
        }
        return prefijo.startsWith("1A") || prefijo.startsWith("1B") ? ALMACEN : OTRO;
    }
}
