package co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto;

import co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.dto.BodegaDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.EstadoSolicitudMaterial;

import java.time.LocalDateTime;
import java.util.List;

/** Lo que una orden de producción pide a un almacén para una fábrica. */
public record SolicitudMaterialDTO(
        Long id,
        String numero,
        EstadoSolicitudMaterial estado,
        Long ordenProduccionId,
        String numeroOrdenProduccion,
        /** Almacén que despacha. */
        BodegaDTO bodegaOrigen,
        /** Fábrica que recibe y consume. */
        BodegaDTO fabrica,
        String usuarioCreacion,
        LocalDateTime fechaCreacion,
        String usuarioDespacho,
        LocalDateTime fechaDespacho,
        String usuarioRecepcion,
        LocalDateTime fechaRecepcion,
        String usuarioAnulacion,
        LocalDateTime fechaAnulacion,
        String motivoAnulacion,
        List<LineaSolicitudDTO> lineas
) {}
