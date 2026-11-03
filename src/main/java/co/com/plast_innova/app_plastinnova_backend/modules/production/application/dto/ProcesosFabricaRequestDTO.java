package co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/** Todos los procesos que hace la fábrica (reemplaza los que tenía; vacío = ninguno). */
public record ProcesosFabricaRequestDTO(
        @NotNull(message = "Indique los procesos de la fábrica")
        List<@NotNull Integer> etapaIds
) {}
