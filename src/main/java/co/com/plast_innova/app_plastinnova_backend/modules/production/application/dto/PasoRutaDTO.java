package co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto;

import co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.dto.BodegaDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.order.application.dto.EstadoResponseDTO;

/** Paso de una ruta. fabrica es null en las rutas creadas antes de las fábricas, hasta que se editen. */
public record PasoRutaDTO(
        EstadoResponseDTO etapa,
        BodegaDTO fabrica,
        /** null: la misma fábrica para los pedidos internacionales. */
        BodegaDTO fabricaInternacional
) {}
