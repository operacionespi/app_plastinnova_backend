package co.com.plast_innova.app_plastinnova_backend.modules.production.application.services;

import co.com.plast_innova.app_plastinnova_backend.modules.catalog.domain.EstadoDetalle;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.services.AlmacenProductoTerminado;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.services.InventarioService;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.services.ReferenciaMovimiento;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.domain.ReservaInventario;
import co.com.plast_innova.app_plastinnova_backend.modules.material.domain.Bodega;
import co.com.plast_innova.app_plastinnova_backend.modules.material.domain.Item;
import co.com.plast_innova.app_plastinnova_backend.modules.material.repositories.ItemRepository;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.BajaProcesoRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.EntregaProcesoRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.OrdenProduccionDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.EntregaProceso;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.EstadoOrdenProduccion;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.OrdenProduccion;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.OrdenProduccionEtapa;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.OrdenProduccionProducto;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.TipoEntregaProceso;
import co.com.plast_innova.app_plastinnova_backend.modules.production.repositories.EntregaProcesoRepository;
import co.com.plast_innova.app_plastinnova_backend.modules.production.repositories.OrdenProduccionProductoRepository;
import co.com.plast_innova.app_plastinnova_backend.shared.domain.Decimales;
import co.com.plast_innova.app_plastinnova_backend.shared.domain.FechaUtc;
import co.com.plast_innova.app_plastinnova_backend.shared.domain.Texto;
import co.com.plast_innova.app_plastinnova_backend.shared.exception.BusinessRuleException;
import co.com.plast_innova.app_plastinnova_backend.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Entregas entre procesos de un producto de la orden:
 * <ul>
 *   <li><b>Avance</b>: al proceso siguiente de su ruta. Desde el último va al almacén: las piezas entran al slot de
 *       producción de la bodega destino y quedan comprometidas para las líneas que las esperan.</li>
 *   <li><b>Devolución</b>: a un proceso anterior, con el motivo (reproceso).</li>
 *   <li><b>Baja</b>: desecho. Las piezas salen de la orden.</li>
 * </ul>
 * Los componentes directos de la lista de materiales se consumen en la fábrica del primer paso cuando este entrega las
 * piezas (al siguiente proceso o al almacén) o las da de baja: primero lo reservado por el producto en la fábrica y
 * luego lo libre de ella; si alguno no alcanza se rechaza (hay que despachar antes la solicitud de material). Las piezas
 * devueltas al primer paso no consumen otra vez.
 * Las líneas que sigue el producto quedan en la etapa donde están sus piezas. El producto se bloquea antes que los
 * ítems del inventario, y los ítems en orden de id.
 */
@Service
@RequiredArgsConstructor
public class EntregaProcesoService {

    private final OrdenProduccionProductoRepository productoRepository;
    private final EntregaProcesoRepository entregaRepository;
    private final ItemRepository itemRepository;
    private final InventarioService inventario;
    private final AlmacenProductoTerminado almacen;
    private final RutaProduccionService rutas;
    private final SeguimientoLineas seguimiento;
    private final OrdenProduccionService ordenes;
    private final ReservaComponentesService reservasComponentes;
    private final SolicitudMaterialService solicitudes;

    @Transactional
    public OrdenProduccionDTO entregar(Long ordenId, EntregaProcesoRequestDTO request, String usuario) {
        OrdenProduccionProducto producto = producto(ordenId, request.productoId());
        OrdenProduccionEtapa origen = producto.etapa(request.etapaOrigenId())
                .orElseThrow(() -> new BusinessRuleException("El proceso que entrega no está en la ruta de "
                        + producto.getItem().getCodigo() + "."));
        validarPiezas(producto, origen, request.cantidad());
        String observaciones = Texto.limpiar(request.observaciones());
        EstadoDetalle recepcion = rutas.recepcion();
        int indice = producto.getEtapas().indexOf(origen);
        boolean ultimo = indice == producto.getEtapas().size() - 1;
        TipoEntregaProceso tipo;
        EstadoDetalle destino;

        if (request.etapaDestinoId().equals(recepcion.getId())) {
            if (!ultimo) {
                throw new BusinessRuleException(origen.getEtapa().getNombre() + " entrega a "
                        + producto.getEtapas().get(indice + 1).getEtapa().getNombre()
                        + ": solo el último proceso de la ruta entrega al almacén.");
            }
            tipo = TipoEntregaProceso.AVANCE;
            destino = recepcion;
            if (indice == 0) {
                consumir(producto, request.cantidad(), false, true, usuario);
            }
            origen.setCantidad(origen.getCantidad() - request.cantidad());
            recibir(producto, request.cantidad(), usuario);
            producto.setCantidadRecibida(producto.getCantidadRecibida() + request.cantidad());
            seguimiento.comprometer(producto, request.cantidad(), usuario);
        } else {
            OrdenProduccionEtapa llegada = producto.etapa(request.etapaDestinoId())
                    .orElseThrow(() -> new BusinessRuleException("El proceso que recibe no está en la ruta de "
                            + producto.getItem().getCodigo() + "."));
            int destinoIndice = producto.getEtapas().indexOf(llegada);
            if (destinoIndice == indice + 1) {
                tipo = TipoEntregaProceso.AVANCE;
            } else if (destinoIndice < indice) {
                tipo = TipoEntregaProceso.DEVOLUCION;
                if (observaciones == null) {
                    throw new BusinessRuleException("Indique el motivo por el que se devuelven las piezas a "
                            + llegada.getEtapa().getNombre() + ".");
                }
            } else {
                throw new BusinessRuleException(origen.getEtapa().getNombre() + " entrega a "
                        + (ultimo ? recepcion.getNombre() : producto.getEtapas().get(indice + 1).getEtapa().getNombre())
                        + ": no puede saltarse procesos de la ruta.");
            }
            destino = llegada.getEtapa();
            if (indice == 0) {
                consumir(producto, request.cantidad(), false, false, usuario);
            }
            origen.setCantidad(origen.getCantidad() - request.cantidad());
            llegada.setCantidad(llegada.getCantidad() + request.cantidad());
        }
        registrar(producto, tipo, origen.getEtapa(), destino, request.cantidad(), usuario, observaciones);
        cerrar(producto, recepcion, usuario, observaciones);
        reservasComponentes.ajustar(producto);
        return ordenes.obtener(ordenId);
    }

    /** Solo en el primer proceso consumen sus componentes. */
    @Transactional
    public OrdenProduccionDTO darDeBaja(Long ordenId, BajaProcesoRequestDTO request, String usuario) {
        OrdenProduccionProducto producto = producto(ordenId, request.productoId());
        OrdenProduccionEtapa etapa = producto.etapa(request.etapaId())
                .orElseThrow(() -> new BusinessRuleException("El proceso no está en la ruta de "
                        + producto.getItem().getCodigo() + "."));
        validarPiezas(producto, etapa, request.cantidad());
        String motivo = request.motivo().strip();
        if (etapa == producto.primeraEtapa()) {
            consumir(producto, request.cantidad(), true, false, usuario);
        }
        etapa.setCantidad(etapa.getCantidad() - request.cantidad());
        producto.setCantidadBaja(producto.getCantidadBaja() + request.cantidad());
        registrar(producto, TipoEntregaProceso.BAJA, etapa.getEtapa(), null, request.cantidad(), usuario, motivo);
        cerrar(producto, rutas.recepcion(), usuario, "Baja de " + request.cantidad() + " en "
                + etapa.getEtapa().getNombre());
        reservasComponentes.ajustar(producto);
        return ordenes.obtener(ordenId);
    }

    private void validarPiezas(OrdenProduccionProducto producto, OrdenProduccionEtapa etapa, int cantidad) {
        if (cantidad > etapa.getCantidad()) {
            throw new BusinessRuleException("En " + etapa.getEtapa().getNombre() + " hay " + etapa.getCantidad()
                    + " piezas de " + producto.getItem().getCodigo() + ": no se pueden mover " + cantidad + ".");
        }
    }

    /**
     * Las líneas siguen a sus piezas; si el producto terminó y con él todos los de la orden, la orden termina y sus
     * solicitudes de material pendientes se anulan.
     */
    private void cerrar(OrdenProduccionProducto producto, EstadoDetalle recepcion, String usuario, String observaciones) {
        seguimiento.sincronizar(producto, recepcion, usuario, observaciones);
        seguimiento.cerrarSiCompleta(producto.getOrden());
        productoRepository.save(producto);
        if (!producto.getOrden().estaAbierta()) {
            solicitudes.anularPendientes(producto.getOrden(), "La orden terminó.", usuario);
        }
    }

    /**
     * Las piezas que salen del primer proceso consumen los componentes directos en la fábrica del primer paso (si alguno
     * no alcanza no se mueve nada): primero lo que el producto tiene reservado allí y luego lo libre de la fábrica. Las
     * que ya consumieron (devueltas al primer proceso) no consumen otra vez. Si las piezas van al almacén, el ítem
     * producido se bloquea con los componentes, en el mismo orden de id.
     */
    private void consumir(OrdenProduccionProducto producto, int piezas, boolean baja, boolean recibe, String usuario) {
        int porConsumir = Math.min(piezas, producto.porConsumir());
        List<ReservaComponentesService.Requerimiento> componentes = reservasComponentes.requerimientos(producto).stream()
                .sorted(Comparator.comparing((ReservaComponentesService.Requerimiento r) -> r.componente().itemId()))
                .toList();
        if (porConsumir <= 0 || componentes.isEmpty()) {
            producto.setPiezasConsumidas(producto.getPiezasConsumidas() + Math.max(porConsumir, 0));
            return;
        }
        Item item = producto.getItem();
        if (componentes.getFirst().fabrica() == null) {
            throw new BusinessRuleException(item.getCodigo() + " no sabe en qué fábrica consumir sus componentes: "
                    + "asigne la fábrica del primer paso en su ruta de producción.");
        }
        BigDecimal cantidad = BigDecimal.valueOf(porConsumir);
        // Bloqueo de todos los ítems en orden de id: dos órdenes que consumen lo mismo se hacen en fila
        List<Integer> ids = new ArrayList<>(componentes.stream().map(r -> r.componente().itemId()).toList());
        if (recibe) {
            ids.add(item.getId());
        }
        Map<Integer, Item> bloqueados = new HashMap<>();
        ids.stream().distinct().sorted().forEach(i -> bloqueados.put(i, itemRepository.bloquear(i).orElseThrow()));

        Map<String, ReservaInventario> reservas = reservasComponentes.reservasDe(producto);
        List<String> faltantes = new ArrayList<>();
        for (ReservaComponentesService.Requerimiento r : componentes) {
            Bodega fabrica = r.fabrica();
            BigDecimal requerido = r.cantidadPorUnidad().multiply(cantidad);
            BigDecimal reservado = Optional.ofNullable(reservas.get(ReservaComponentesService.clave(
                    r.componente().itemId(), fabrica.getId()))).map(ReservaInventario::getCantidad).orElse(BigDecimal.ZERO);
            BigDecimal libre = inventario.libre(r.componente().itemId(), fabrica.getId()).max(BigDecimal.ZERO);
            if (reservado.add(libre).compareTo(requerido) < 0) {
                faltantes.add(r.componente().codigo() + " en " + fabrica.getCodigo() + ": requiere "
                        + Decimales.paraMostrar(requerido) + " y hay " + Decimales.paraMostrar(reservado)
                        + " reservadas para la orden y " + Decimales.paraMostrar(libre) + " libres");
            }
        }
        if (!faltantes.isEmpty()) {
            throw new BusinessRuleException("No alcanzan los materiales en la fábrica para " + porConsumir
                    + " piezas de " + item.getCodigo() + ". " + String.join("; ", faltantes)
                    + ". Solicite el material y despache la solicitud primero.");
        }
        ReferenciaMovimiento referencia = ReferenciaMovimiento.deOrden(producto.getOrden());
        String consumo = baja ? "Consumo de producción dada de baja" : "Consumo de producción";
        for (ReservaComponentesService.Requerimiento r : componentes) {
            BigDecimal requerido = r.cantidadPorUnidad().multiply(cantidad);
            // Lo reservado deja de estarlo antes de salir: la salida solo revisa que no tome lo de otros
            reservasComponentes.descontar(reservas.get(ReservaComponentesService.clave(r.componente().itemId(),
                    r.fabrica().getId())), requerido);
            BigDecimal faltante = inventario.sacarDeBodega(bloqueados.get(r.componente().itemId()), r.fabrica(),
                    requerido, null, referencia, consumo, usuario);
            if (faltante.signum() > 0) {
                throw new IllegalStateException("Faltaron " + faltante + " de " + r.componente().codigo() + " en "
                        + r.fabrica().getCodigo());
            }
        }
        producto.setPiezasConsumidas(producto.getPiezasConsumidas() + porConsumir);
    }

    /** Las piezas recibidas entran al slot de producción de la bodega destino. */
    private void recibir(OrdenProduccionProducto producto, int piezas, String usuario) {
        Item item = itemRepository.bloquear(producto.getItem().getId()).orElseThrow();
        inventario.entrada(item, almacen.slotRecepcion(producto.getBodegaDestino()), BigDecimal.valueOf(piezas),
                ReferenciaMovimiento.deOrden(producto.getOrden()), "Producción", usuario);
    }

    private void registrar(OrdenProduccionProducto producto, TipoEntregaProceso tipo, EstadoDetalle origen,
                           EstadoDetalle destino, int cantidad, String usuario, String observaciones) {
        entregaRepository.save(EntregaProceso.builder()
                .producto(producto)
                .tipo(tipo)
                .etapaOrigen(origen)
                .etapaDestino(destino)
                .cantidad(cantidad)
                .usuario(usuario)
                .fecha(FechaUtc.ahora())
                .observaciones(observaciones)
                .build());
    }

    private OrdenProduccionProducto producto(Long ordenId, Long productoId) {
        OrdenProduccionProducto producto = productoRepository.bloquear(productoId)
                .filter(p -> p.getOrden().getId().equals(ordenId))
                .orElseThrow(() -> new ResourceNotFoundException("La orden " + ordenId + " no tiene el producto "
                        + productoId + "."));
        OrdenProduccion orden = producto.getOrden();
        if (orden.getEstado() == EstadoOrdenProduccion.PROGRAMADA) {
            throw new BusinessRuleException("La orden " + orden.getNumero() + " está programada: inicie la producción "
                    + "antes de registrar entregas.");
        }
        if (!orden.enProduccion()) {
            throw new BusinessRuleException("La orden " + orden.getNumero() + " está "
                    + orden.getEstado().name().toLowerCase() + ": ya no admite entregas.");
        }
        return producto;
    }
}
