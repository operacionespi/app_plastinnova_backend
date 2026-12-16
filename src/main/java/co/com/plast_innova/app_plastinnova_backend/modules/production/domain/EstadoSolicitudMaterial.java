package co.com.plast_innova.app_plastinnova_backend.modules.production.domain;

/** Ver V28__solicitudes_material.sql. */
public enum EstadoSolicitudMaterial {
    /** Por despachar desde el almacén. */
    PENDIENTE,
    /** El almacén la despachó completa: el material está en la fábrica, reservado para la orden. */
    DESPACHADA,
    /** La fábrica confirmó que le llegó. */
    RECIBIDA,
    ANULADA
}
