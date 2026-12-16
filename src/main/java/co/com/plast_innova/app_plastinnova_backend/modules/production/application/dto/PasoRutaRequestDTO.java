package co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto;

import jakarta.validation.constraints.NotNull;

/** Un paso de la ruta: el proceso y la fábrica que lo hace. */
public record PasoRutaRequestDTO(
        @NotNull(message = "Indique el proceso del paso")
        Integer etapaId,

        @NotNull(message = "Indique la fábrica que hace el paso")
        Integer fabricaId,

        /** Fábrica que lo hace para los pedidos internacionales (vacío: la misma). */
        Integer fabricaInternacionalId
) {}
