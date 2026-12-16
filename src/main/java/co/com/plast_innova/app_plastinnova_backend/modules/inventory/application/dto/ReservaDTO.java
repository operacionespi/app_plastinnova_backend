package co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.dto;

import co.com.plast_innova.app_plastinnova_backend.modules.inventory.domain.ReservaInventario;
import co.com.plast_innova.app_plastinnova_backend.modules.order.domain.PedidoDetalle;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.OrdenProduccionProducto;
import co.com.plast_innova.app_plastinnova_backend.shared.domain.Decimales;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Una reserva vigente, para el listado del inventario: de una línea de pedido (campos del pedido llenos) o de un
 * producto de una orden de producción (campos de la orden llenos).
 */
public record ReservaDTO(
        Long id,
        Long pedidoId,
        String numeroPedido,
        Integer posicion,
        Long ordenId,
        String numeroOrden,
        /** Producto de la orden que consume el componente reservado. */
        String productoOrden,
        String itemCodigo,
        String itemDescripcion,
        String unidad,
        String bodega,
        BigDecimal cantidad,
        Integer cantidadSolicitada,
        String estadoLinea,
        String usuario,
        LocalDateTime fecha
) {
    public static ReservaDTO de(ReservaInventario r) {
        PedidoDetalle d = r.getPedidoDetalle();
        OrdenProduccionProducto p = r.getOrdenProducto();
        return new ReservaDTO(r.getId(),
                d == null ? null : d.getPedido().getId(), d == null ? null : d.getPedido().getNumeroPedido(),
                d == null ? null : d.getPosicion(),
                p == null ? null : p.getOrden().getId(), p == null ? null : p.getOrden().getNumero(),
                p == null ? null : p.getItem().getCodigo(),
                r.getItem().getCodigo(), r.getItem().getDescripcion(), r.getItem().getUnidad(), r.getBodega().getCodigo(),
                Decimales.paraMostrar(r.getCantidad()), d == null ? null : d.getCantidadSolicitada(),
                d == null ? null : d.getEstadoActual().getNombre(), r.getUsuario(), r.getFecha());
    }
}
