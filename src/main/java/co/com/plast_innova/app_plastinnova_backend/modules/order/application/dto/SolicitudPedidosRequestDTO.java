package co.com.plast_innova.app_plastinnova_backend.modules.order.application.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Pedidos que pasan a Solicitado de una vez (los que entran a producción).
 *
 * @param pedidoIds     ids internos, hasta 200
 * @param observaciones quedan en el historial de cada pedido
 */
public record SolicitudPedidosRequestDTO(
        @NotEmpty(message = "Seleccione al menos un pedido")
        @Size(max = 200, message = "Se solicitan hasta 200 pedidos a la vez")
        List<@NotNull Long> pedidoIds,

        @Size(max = 500, message = "Las observaciones no pueden exceder los 500 caracteres")
        String observaciones
) {}
