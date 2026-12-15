package co.com.plast_innova.app_plastinnova_backend.modules.order.application.services;

import co.com.plast_innova.app_plastinnova_backend.modules.catalog.domain.EstadoPedido;
import co.com.plast_innova.app_plastinnova_backend.modules.catalog.repositories.EstadoPedidoRepository;
import co.com.plast_innova.app_plastinnova_backend.modules.order.application.dto.CambioEstadoPedidoRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.order.application.dto.PedidoResponseDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.order.application.dto.SolicitudPedidosRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.order.application.dto.SolicitudPedidosResponseDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.order.domain.Pedido;
import co.com.plast_innova.app_plastinnova_backend.modules.order.repositories.PedidoRepository;
import co.com.plast_innova.app_plastinnova_backend.shared.exception.BusinessRuleException;
import co.com.plast_innova.app_plastinnova_backend.shared.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Solicitar varios pedidos a la vez: cada uno pasa a Solicitado (app.produccion.estado-pedido-para-orden) con el
 * mismo cambio de estado que uno solo, en su propia transacción. Los que no pueden (otra transición, eliminado en
 * FileMaker, cambiado al mismo tiempo) se informan sin detener a los demás.
 */
@Service
public class SolicitudPedidosService {

    private final PedidoService pedidoService;
    private final PedidoRepository pedidoRepository;
    private final EstadoPedidoRepository estadoPedidoRepository;
    private final String codigoSolicitado;

    public SolicitudPedidosService(PedidoService pedidoService, PedidoRepository pedidoRepository,
                                   EstadoPedidoRepository estadoPedidoRepository,
                                   @Value("${app.produccion.estado-pedido-para-orden}") String codigoSolicitado) {
        this.pedidoService = pedidoService;
        this.pedidoRepository = pedidoRepository;
        this.estadoPedidoRepository = estadoPedidoRepository;
        this.codigoSolicitado = codigoSolicitado;
    }

    /** Sin transacción propia: cada pedido se confirma o se revierte solo. */
    public SolicitudPedidosResponseDTO solicitar(SolicitudPedidosRequestDTO request, String emailOperador) {
        EstadoPedido solicitado = estadoPedidoRepository.findByCodigo(codigoSolicitado)
                .orElseThrow(() -> new BusinessRuleException("No existe el estado de pedido " + codigoSolicitado
                        + ": créelo en el catálogo de estados."));
        String observaciones = request.observaciones() == null || request.observaciones().isBlank()
                ? null : request.observaciones().strip();
        CambioEstadoPedidoRequestDTO cambio = new CambioEstadoPedidoRequestDTO(solicitado.getId(), observaciones);

        List<String> solicitados = new ArrayList<>();
        List<SolicitudPedidosResponseDTO.PedidoRechazado> rechazados = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(request.pedidoIds())) {
            try {
                PedidoResponseDTO pedido = pedidoService.transicionarEstadoPedido(id, cambio, emailOperador);
                solicitados.add(pedido.numeroPedido());
            } catch (BusinessRuleException | ResourceNotFoundException e) {
                rechazados.add(rechazo(id, e.getMessage()));
            } catch (ObjectOptimisticLockingFailureException e) {
                rechazados.add(rechazo(id, "Otro usuario lo modificó al mismo tiempo: inténtelo de nuevo."));
            }
        }
        return new SolicitudPedidosResponseDTO(solicitados, rechazados);
    }

    private SolicitudPedidosResponseDTO.PedidoRechazado rechazo(Long id, String motivo) {
        String numero = pedidoRepository.findById(id).map(Pedido::getNumeroPedido).orElse(null);
        return new SolicitudPedidosResponseDTO.PedidoRechazado(id, numero, motivo);
    }
}
