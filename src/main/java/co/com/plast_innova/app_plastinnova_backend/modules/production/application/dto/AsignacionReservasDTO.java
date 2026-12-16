package co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto;

import java.util.List;

/** Resultado de reservar componentes para las órdenes de producción. */
public record AsignacionReservasDTO(
        /** Componentes que quedaron reservados completos en esta asignación. */
        int componentesReservados,
        /** Componentes a los que no les alcanzó lo libre (siguen sin reservar o incompletos). */
        int componentesPendientes,
        /** Órdenes con algún componente pendiente. */
        List<String> ordenesPendientes,
        /** Detalle de cada componente pendiente: orden, componente, bodega, lo que falta y lo libre. */
        List<String> detallePendientes
) {}
