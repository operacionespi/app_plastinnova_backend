package co.com.plast_innova.app_plastinnova_backend.modules.production.domain;

/** Ver V26__estados_orden_produccion.sql. */
public enum EstadoOrdenProduccion {
    /** Recién creada: se edita y reserva componentes; aún no admite entregas entre procesos. */
    PROGRAMADA,
    /** Inició con todos sus componentes reservados: sus productos recorren los procesos de su ruta. */
    EN_PRODUCCION,
    /** Cada producto llegó al almacén o se dio de baja. */
    TERMINADA,
    ANULADA
}
