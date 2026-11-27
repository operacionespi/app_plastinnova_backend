package co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.services;

import co.com.plast_innova.app_plastinnova_backend.modules.inventory.domain.Slot;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.repositories.SlotRepository;
import co.com.plast_innova.app_plastinnova_backend.modules.material.domain.Bodega;
import co.com.plast_innova.app_plastinnova_backend.modules.material.repositories.BodegaRepository;
import co.com.plast_innova.app_plastinnova_backend.modules.order.domain.PedidoDetalle;
import co.com.plast_innova.app_plastinnova_backend.modules.order.domain.TipoAlistamiento;
import co.com.plast_innova.app_plastinnova_backend.shared.exception.BusinessRuleException;
import co.com.plast_innova.app_plastinnova_backend.shared.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Bodegas de producto terminado por defecto: 1P004 para las líneas nacionales y 1P003 para las internacionales
 * (app.inventario.bodega-pt-*). En ellas reservan los pedidos, entra lo producido para ellos y de ellas salen los
 * despachos, salvo que la reserva de la línea esté en otra bodega elegida por el usuario. Lo producido entra al slot de
 * recepción de la bodega cuando la línea llega a la etapa de almacén.
 */
@Component
public class AlmacenProductoTerminado {

    private final BodegaRepository bodegaRepository;
    private final SlotRepository slotRepository;
    private final String nacional;
    private final String internacional;
    private final String estadoRecepcion;
    private final String slotRecepcion;

    public AlmacenProductoTerminado(BodegaRepository bodegaRepository, SlotRepository slotRepository,
                                    @Value("${app.inventario.bodega-pt-nacional}") String nacional,
                                    @Value("${app.inventario.bodega-pt-internacional}") String internacional,
                                    @Value("${app.inventario.estado-linea-recepcion}") String estadoRecepcion,
                                    @Value("${app.inventario.slot-recepcion}") String slotRecepcion) {
        this.bodegaRepository = bodegaRepository;
        this.slotRepository = slotRepository;
        this.nacional = nacional.strip();
        this.internacional = internacional.strip();
        this.estadoRecepcion = estadoRecepcion.strip();
        this.slotRecepcion = slotRecepcion.strip().toUpperCase();
    }

    /** Código de la bodega por defecto del tipo de alistamiento (sin tipo: nacional). */
    public String codigo(TipoAlistamiento tipo) {
        return tipo == TipoAlistamiento.INTERNACIONAL ? internacional : nacional;
    }

    /** Código de la etapa en que lo producido llega a la bodega. */
    public String codigoEstadoRecepcion() {
        return estadoRecepcion;
    }

    /** La línea entra a la etapa en que lo producido llega a la bodega (Almacén 1). */
    public boolean esRecepcion(String codigoEstado) {
        return estadoRecepcion.equalsIgnoreCase(codigoEstado);
    }

    /** Bodega por defecto del tipo de alistamiento. Las bodegas llegan con la carga de la lista de materiales. */
    public Bodega obtener(TipoAlistamiento tipo) {
        String codigo = codigo(tipo);
        return bodegaRepository.findByCodigo(codigo).orElseThrow(() -> new BusinessRuleException(
                "La bodega de producto terminado " + codigo + " no existe: cargue la lista de materiales."));
    }

    /** Bodega por defecto de la línea según su tipo de alistamiento. */
    public Bodega deLinea(PedidoDetalle detalle) {
        return obtener(detalle.getTipoAlistamiento());
    }

    /** Una bodega elegida por el usuario. */
    public Bodega porCodigo(String codigo) {
        return bodegaRepository.findByCodigo(codigo.strip())
                .orElseThrow(() -> new ResourceNotFoundException("La bodega " + codigo.strip() + " no existe."));
    }

    /** Slot de la bodega donde entra lo producido; se crea la primera vez que se necesita. */
    public Slot slotRecepcion(Bodega bodega) {
        return slotRepository.findByBodegaIdAndCodigo(bodega.getId(), slotRecepcion).orElseGet(() -> {
            Slot nuevo = new Slot();
            nuevo.setBodega(bodega);
            nuevo.setCodigo(slotRecepcion);
            nuevo.setDescripcion("Recepción de producción");
            return slotRepository.save(nuevo);
        });
    }
}
