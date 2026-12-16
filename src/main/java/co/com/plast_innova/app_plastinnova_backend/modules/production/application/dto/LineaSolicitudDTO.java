package co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto;

import java.math.BigDecimal;
import java.util.List;

/** Un componente de la solicitud, para un producto de la orden. */
public record LineaSolicitudDTO(
        Long id,
        /** Producto de la orden que lo consume. */
        Long productoId,
        String productoCodigo,
        String itemCodigo,
        String itemDescripcion,
        String unidad,
        BigDecimal cantidad,
        /** Lo despachado (null mientras está pendiente). */
        BigDecimal cantidadDespachada,
        /** Pendiente, en el detalle: saldos del componente en los slots del almacén, del mayor al menor. */
        List<SaldoSlotDTO> saldos
) {}
