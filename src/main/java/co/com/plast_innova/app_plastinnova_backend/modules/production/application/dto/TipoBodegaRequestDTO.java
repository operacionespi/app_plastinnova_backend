package co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto;

import co.com.plast_innova.app_plastinnova_backend.modules.material.domain.TipoBodega;
import jakarta.validation.constraints.NotNull;

public record TipoBodegaRequestDTO(
        @NotNull(message = "Indique el tipo de la bodega")
        TipoBodega tipo
) {}
