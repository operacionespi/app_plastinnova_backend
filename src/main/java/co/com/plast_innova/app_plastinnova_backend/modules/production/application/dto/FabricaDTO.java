package co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto;

import co.com.plast_innova.app_plastinnova_backend.modules.material.domain.TipoBodega;
import co.com.plast_innova.app_plastinnova_backend.modules.order.application.dto.EstadoResponseDTO;

import java.util.List;

/** Una bodega con su tipo y, si es fábrica, los procesos que hace (en el orden del catálogo). */
public record FabricaDTO(
        Integer id,
        String codigo,
        String descripcion,
        TipoBodega tipo,
        List<EstadoResponseDTO> procesos
) {}
