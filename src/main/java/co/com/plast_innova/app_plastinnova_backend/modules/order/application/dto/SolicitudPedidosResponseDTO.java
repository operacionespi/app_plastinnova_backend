package co.com.plast_innova.app_plastinnova_backend.modules.order.application.dto;

import java.util.List;

/**
 * Resultado de solicitar varios pedidos: cada uno se cambia por separado, así que unos pueden pasar y otros no.
 *
 * @param solicitados números de los pedidos que quedaron en Solicitado
 * @param rechazados  los que no, con el motivo
 */
public record SolicitudPedidosResponseDTO(List<String> solicitados, List<PedidoRechazado> rechazados) {

    public record PedidoRechazado(Long pedidoId, String numeroPedido, String motivo) {}
}
