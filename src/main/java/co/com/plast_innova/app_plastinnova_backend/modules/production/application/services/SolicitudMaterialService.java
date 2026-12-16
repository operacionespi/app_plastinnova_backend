package co.com.plast_innova.app_plastinnova_backend.modules.production.application.services;

import co.com.plast_innova.app_plastinnova_backend.modules.auth.application.services.AlcanceBodegas;
import co.com.plast_innova.app_plastinnova_backend.modules.auth.application.services.AlcanceBodegasService;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.dto.BodegaDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.services.AlmacenProductoTerminado;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.services.InventarioService;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.services.ReferenciaMovimiento;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.domain.ReservaInventario;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.domain.Slot;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.repositories.ExistenciaRepository;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.repositories.SlotRepository;
import co.com.plast_innova.app_plastinnova_backend.modules.material.domain.Bodega;
import co.com.plast_innova.app_plastinnova_backend.modules.material.domain.Item;
import co.com.plast_innova.app_plastinnova_backend.modules.material.repositories.ItemRepository;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.DespachoSolicitudRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.LineaSolicitudDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.SaldoSlotDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.SolicitudMaterialDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.EstadoSolicitudMaterial;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.HistorialOrdenProduccion;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.OrdenProduccion;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.OrdenProduccionProducto;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.SolicitudMaterial;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.SolicitudMaterialLinea;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.TipoHistorialOrden;
import co.com.plast_innova.app_plastinnova_backend.modules.production.repositories.HistorialOrdenProduccionRepository;
import co.com.plast_innova.app_plastinnova_backend.modules.production.repositories.OrdenProduccionProductoRepository;
import co.com.plast_innova.app_plastinnova_backend.modules.production.repositories.SolicitudMaterialRepository;
import co.com.plast_innova.app_plastinnova_backend.shared.domain.Decimales;
import co.com.plast_innova.app_plastinnova_backend.shared.domain.FechaUtc;
import co.com.plast_innova.app_plastinnova_backend.shared.exception.BusinessRuleException;
import co.com.plast_innova.app_plastinnova_backend.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Solicitudes de material: una orden de producción pide a los almacenes los componentes que tiene reservados, para la
 * fábrica del primer paso de la ruta de cada producto (ver V28__solicitudes_material.sql).
 * <ul>
 *   <li><b>Solicitar</b> ({@link #crear}): por almacén y fábrica, lo reservado en el almacén que aún no piden otras
 *       solicitudes pendientes.</li>
 *   <li><b>Despachar</b>: completa. Cada línea se traslada del almacén al slot de recepción de la fábrica y la reserva
 *       del producto pasa a la fábrica.</li>
 *   <li><b>Recibir</b>: la fábrica confirma; no mueve inventario.</li>
 *   <li><b>Anular</b>: solo pendiente; también al liberar los componentes o cerrarse la orden.</li>
 * </ul>
 * La solicitud se bloquea antes que los ítems del inventario, y los ítems en orden de id.
 * <p>
 * Bodegas por usuario (V29, {@link AlcanceBodegas}): quien tiene bodegas asignadas ve solo las solicitudes que salen
 * de ellas o llegan a ellas, despacha solo desde sus almacenes y confirma solo en sus fábricas.
 */
@Service
@RequiredArgsConstructor
public class SolicitudMaterialService {

    private final SolicitudMaterialRepository solicitudRepository;
    private final OrdenProduccionProductoRepository productoRepository;
    private final HistorialOrdenProduccionRepository historialRepository;
    private final ItemRepository itemRepository;
    private final ExistenciaRepository existenciaRepository;
    private final SlotRepository slotRepository;
    private final InventarioService inventario;
    private final AlmacenProductoTerminado almacen;
    private final ReservaComponentesService reservasComponentes;
    private final AlcanceBodegasService alcanceBodegas;

    /**
     * Bandeja: de la más antigua a la más reciente, por estados, almacén de origen y fábrica; solo las de las bodegas
     * del usuario.
     */
    @Transactional(readOnly = true)
    public Page<SolicitudMaterialDTO> listar(String texto, Collection<EstadoSolicitudMaterial> estados, Integer origenId,
                                             Integer fabricaId, Pageable pageable, String usuario) {
        AlcanceBodegas alcance = alcanceBodegas.de(usuario);
        if (alcance.ninguna()) {
            return Page.empty(pageable);
        }
        boolean todos = estados == null || estados.isEmpty();
        return solicitudRepository.buscar(texto == null ? "" : texto.strip(), todos,
                todos ? List.of(EstadoSolicitudMaterial.values()) : estados, origenId, fabricaId,
                alcance.todas(), alcance.todas() ? List.of(0) : alcance.ids(), pageable)
                .map(s -> dto(s, false));
    }

    /** Pendiente, con los saldos de cada componente en los slots del almacén. De otras bodegas: no existe. */
    @Transactional(readOnly = true)
    public SolicitudMaterialDTO obtener(Long id, String usuario) {
        SolicitudMaterial solicitud = detalle(id);
        AlcanceBodegas alcance = alcanceBodegas.de(usuario);
        if (!alcance.incluye(solicitud.getBodegaOrigen()) && !alcance.incluye(solicitud.getFabrica())) {
            throw noExiste(id);
        }
        return dto(solicitud, true);
    }

    private SolicitudMaterialDTO obtener(Long id) {
        return dto(detalle(id), true);
    }

    /** Las solicitudes de la orden, de la más reciente. */
    @Transactional(readOnly = true)
    public List<SolicitudMaterialDTO> deOrden(Long ordenId) {
        return solicitudRepository.findByOrdenIdOrderByIdDesc(ordenId).stream().map(s -> dto(s, false)).toList();
    }

    /**
     * «Solicitar material»: por cada componente que se despacha, lo que el producto tiene reservado en el almacén menos
     * lo que ya piden las solicitudes pendientes. Una solicitud por almacén y fábrica. Se rechaza si algún producto no
     * tiene fábrica en el primer paso o si no hay nada por solicitar.
     */
    @Transactional
    public List<SolicitudMaterial> crear(OrdenProduccion orden, String usuario) {
        if (!orden.estaAbierta()) {
            throw new BusinessRuleException("La orden " + orden.getNumero() + " está "
                    + orden.getEstado().name().toLowerCase() + ": no solicita material.");
        }
        List<String> sinFabrica = reservasComponentes.sinFabrica(orden);
        if (!sinFabrica.isEmpty()) {
            throw new BusinessRuleException("Asigne la fábrica del primer paso en la ruta de producción de: "
                    + String.join(", ", sinFabrica) + ".");
        }
        // Dos solicitudes de la misma orden se hacen en fila
        orden.getProductos().stream().map(OrdenProduccionProducto::getId).sorted()
                .forEach(id -> productoRepository.bloquear(id).orElseThrow());

        Map<String, SolicitudMaterial> porDestino = new LinkedHashMap<>();
        for (OrdenProduccionProducto producto : orden.getProductos()) {
            Map<String, ReservaInventario> reservas = reservasComponentes.reservasDe(producto);
            for (ReservaComponentesService.Requerimiento r : reservasComponentes.requerimientos(producto)) {
                if (!r.seDespacha()) {
                    continue;
                }
                ReservaInventario enAlmacen = reservas.get(ReservaComponentesService.clave(r.componente().itemId(),
                        r.bodega().getId()));
                if (enAlmacen == null) {
                    continue;
                }
                BigDecimal porSolicitar = enAlmacen.getCantidad().subtract(solicitudRepository.pendientePorDespachar(
                        producto.getId(), r.componente().itemId(), r.bodega().getId()));
                if (porSolicitar.signum() <= 0) {
                    continue;
                }
                SolicitudMaterial solicitud = porDestino.computeIfAbsent(r.bodega().getId() + ">" + r.fabrica().getId(),
                        k -> nueva(orden, r.bodega(), r.fabrica(), usuario));
                SolicitudMaterialLinea linea = new SolicitudMaterialLinea();
                linea.setSolicitud(solicitud);
                linea.setProducto(producto);
                linea.setItem(enAlmacen.getItem());
                linea.setCantidad(porSolicitar.setScale(Decimales.ESCALA));
                solicitud.getLineas().add(linea);
            }
        }
        if (porDestino.isEmpty()) {
            List<String> faltantes = reservasComponentes.faltantes(orden);
            throw new BusinessRuleException("La orden " + orden.getNumero() + " no tiene componentes reservados por "
                    + "solicitar" + (faltantes.isEmpty() ? ": ya se pidió todo lo reservado."
                    : ". Faltan por reservar: " + String.join("; ", faltantes) + "."));
        }
        List<SolicitudMaterial> creadas = new ArrayList<>();
        for (SolicitudMaterial solicitud : porDestino.values()) {
            solicitud.setNumero("SOL-%06d".formatted(solicitudRepository.siguienteNumero()));
            creadas.add(solicitudRepository.save(solicitud));
        }
        solicitudRepository.flush();
        return creadas;
    }

    /**
     * Despacho completo: cada línea pasa lo que el producto sigue teniendo reservado en el almacén (hasta lo pedido) al
     * slot de recepción de la fábrica, y la reserva con él. Si las existencias del almacén no alcanzan no se mueve nada.
     */
    @Transactional
    public SolicitudMaterialDTO despachar(Long id, DespachoSolicitudRequestDTO request, String usuario) {
        SolicitudMaterial solicitud = bloquear(id);
        exigirBodega(usuario, solicitud.getBodegaOrigen(), solicitud, "despachar");
        exigirEstado(solicitud, EstadoSolicitudMaterial.PENDIENTE, "despachar");
        OrdenProduccion orden = solicitud.getOrden();
        if (!orden.estaAbierta()) {
            throw new BusinessRuleException("La orden " + orden.getNumero() + " está "
                    + orden.getEstado().name().toLowerCase() + ": anule la solicitud " + solicitud.getNumero() + ".");
        }
        Bodega origen = solicitud.getBodegaOrigen();
        Bodega fabrica = solicitud.getFabrica();
        Map<Long, Slot> preferidos = preferidos(solicitud, request);
        List<SolicitudMaterialLinea> lineas = solicitud.getLineas().stream()
                .sorted(Comparator.comparing((SolicitudMaterialLinea l) -> l.getItem().getId()))
                .toList();
        Map<Integer, Item> bloqueados = new HashMap<>();
        lineas.stream().map(l -> l.getItem().getId()).distinct().sorted()
                .forEach(i -> bloqueados.put(i, itemRepository.bloquear(i).orElseThrow()));

        Slot recepcion = almacen.slotRecepcion(fabrica);
        ReferenciaMovimiento referencia = ReferenciaMovimiento.deSolicitud(solicitud);
        BigDecimal total = BigDecimal.ZERO;
        for (SolicitudMaterialLinea linea : lineas) {
            Item item = bloqueados.get(linea.getItem().getId());
            // La reserva sale del almacén antes que las existencias: el traslado solo revisa que no tome lo de otros
            BigDecimal pasa = reservasComponentes.trasladar(linea.getProducto(), item, origen, fabrica,
                    linea.getCantidad(), usuario);
            linea.setCantidadDespachada(pasa.setScale(Decimales.ESCALA));
            if (pasa.signum() <= 0) {
                continue;
            }
            BigDecimal faltante = inventario.trasladarDeBodega(item, origen, recepcion, pasa,
                    preferidos.get(linea.getId()), referencia, "Despacho de solicitud de material", usuario);
            if (faltante.signum() > 0) {
                throw new BusinessRuleException("No hay suficiente " + item.getCodigo() + " en " + origen.getCodigo()
                        + ": faltan " + Decimales.paraMostrar(faltante) + " para despachar " + solicitud.getNumero()
                        + ". Revise las existencias del almacén.");
            }
            total = total.add(pasa);
        }
        if (total.signum() <= 0) {
            throw new BusinessRuleException("La orden " + orden.getNumero() + " ya no tiene reservado en "
                    + origen.getCodigo() + " nada de lo que pide " + solicitud.getNumero() + ": anule la solicitud.");
        }
        solicitud.setEstado(EstadoSolicitudMaterial.DESPACHADA);
        solicitud.setUsuarioDespacho(usuario);
        solicitud.setFechaDespacho(FechaUtc.ahora());
        solicitudRepository.save(solicitud);
        registrar(orden, usuario, "Despacha " + solicitud.getNumero() + " de " + origen.getCodigo() + " a "
                + fabrica.getCodigo() + ".");
        return obtener(id);
    }

    /** La fábrica confirma que le llegó lo despachado. */
    @Transactional
    public SolicitudMaterialDTO recibir(Long id, String usuario) {
        SolicitudMaterial solicitud = bloquear(id);
        exigirBodega(usuario, solicitud.getFabrica(), solicitud, "recibir");
        exigirEstado(solicitud, EstadoSolicitudMaterial.DESPACHADA, "recibir");
        solicitud.setEstado(EstadoSolicitudMaterial.RECIBIDA);
        solicitud.setUsuarioRecepcion(usuario);
        solicitud.setFechaRecepcion(FechaUtc.ahora());
        solicitudRepository.save(solicitud);
        registrar(solicitud.getOrden(), usuario, solicitud.getFabrica().getCodigo() + " recibe "
                + solicitud.getNumero() + ".");
        return obtener(id);
    }

    @Transactional
    public SolicitudMaterialDTO anular(Long id, String motivo, String usuario) {
        SolicitudMaterial solicitud = bloquear(id);
        exigirEstado(solicitud, EstadoSolicitudMaterial.PENDIENTE, "anular");
        anular(solicitud, motivo.strip(), usuario);
        registrar(solicitud.getOrden(), usuario, "Anula " + solicitud.getNumero() + ": " + motivo.strip());
        return obtener(id);
    }

    /** Las solicitudes pendientes de la orden se anulan (liberó sus componentes, terminó o se anuló). */
    @Transactional
    public void anularPendientes(OrdenProduccion orden, String motivo, String usuario) {
        solicitudRepository.findByOrdenIdAndEstado(orden.getId(), EstadoSolicitudMaterial.PENDIENTE)
                .forEach(s -> anular(s, motivo, usuario));
    }

    /** El producto figura en alguna solicitud (no se puede quitar de la orden). */
    public boolean tieneSolicitudes(OrdenProduccionProducto producto) {
        return solicitudRepository.existsByLineasProductoId(producto.getId());
    }

    private void anular(SolicitudMaterial solicitud, String motivo, String usuario) {
        solicitud.setEstado(EstadoSolicitudMaterial.ANULADA);
        solicitud.setUsuarioAnulacion(usuario);
        solicitud.setFechaAnulacion(FechaUtc.ahora());
        solicitud.setMotivoAnulacion(motivo == null || motivo.length() <= 500 ? motivo : motivo.substring(0, 499) + "…");
        solicitudRepository.save(solicitud);
    }

    private SolicitudMaterial nueva(OrdenProduccion orden, Bodega origen, Bodega fabrica, String usuario) {
        SolicitudMaterial solicitud = new SolicitudMaterial();
        solicitud.setOrden(orden);
        solicitud.setBodegaOrigen(origen);
        solicitud.setFabrica(fabrica);
        solicitud.setUsuarioCreacion(usuario);
        solicitud.setFechaCreacion(FechaUtc.ahora());
        return solicitud;
    }

    /** Slot elegido para cada línea: debe ser del almacén que despacha. */
    private Map<Long, Slot> preferidos(SolicitudMaterial solicitud, DespachoSolicitudRequestDTO request) {
        Map<Long, Slot> preferidos = new HashMap<>();
        if (request == null || request.slots() == null) {
            return preferidos;
        }
        for (DespachoSolicitudRequestDTO.SlotLinea s : request.slots()) {
            if (solicitud.getLineas().stream().noneMatch(l -> l.getId().equals(s.lineaId()))) {
                throw new ResourceNotFoundException("La solicitud " + solicitud.getNumero() + " no tiene la línea "
                        + s.lineaId() + ".");
            }
            Slot slot = slotRepository.findWithBodegaById(s.slotId())
                    .orElseThrow(() -> new ResourceNotFoundException("El slot " + s.slotId() + " no existe."));
            if (!slot.getBodega().getId().equals(solicitud.getBodegaOrigen().getId())) {
                throw new BusinessRuleException("El slot " + slot.getBodega().getCodigo() + " / " + slot.getCodigo()
                        + " no es de " + solicitud.getBodegaOrigen().getCodigo() + ", el almacén que despacha.");
            }
            preferidos.put(s.lineaId(), slot);
        }
        return preferidos;
    }

    /** Despacha desde sus almacenes y recibe en sus fábricas. */
    private void exigirBodega(String usuario, Bodega bodega, SolicitudMaterial solicitud, String accion) {
        if (!alcanceBodegas.de(usuario).incluye(bodega)) {
            throw new AccessDeniedException("No atiende " + bodega.getCodigo() + ": no puede " + accion + " "
                    + solicitud.getNumero() + ".");
        }
    }

    private static ResourceNotFoundException noExiste(Long id) {
        return new ResourceNotFoundException("La solicitud de material " + id + " no existe.");
    }

    private static void exigirEstado(SolicitudMaterial solicitud, EstadoSolicitudMaterial estado, String accion) {
        if (solicitud.getEstado() != estado) {
            throw new BusinessRuleException("La solicitud " + solicitud.getNumero() + " está "
                    + solicitud.getEstado().name().toLowerCase() + ": no se puede " + accion + ".");
        }
    }

    private void registrar(OrdenProduccion orden, String usuario, String observaciones) {
        historialRepository.save(HistorialOrdenProduccion.builder()
                .orden(orden)
                .tipo(TipoHistorialOrden.EDICION)
                .usuario(usuario)
                .fecha(FechaUtc.ahora())
                .observaciones(observaciones.length() <= 500 ? observaciones : observaciones.substring(0, 499) + "…")
                .build());
    }

    private SolicitudMaterial bloquear(Long id) {
        solicitudRepository.bloquear(id).orElseThrow(() -> noExiste(id));
        return detalle(id);
    }

    private SolicitudMaterial detalle(Long id) {
        return solicitudRepository.findDetalleById(id).orElseThrow(() -> noExiste(id));
    }

    private SolicitudMaterialDTO dto(SolicitudMaterial s, boolean conSaldos) {
        boolean saldos = conSaldos && s.pendiente();
        List<LineaSolicitudDTO> lineas = s.getLineas().stream()
                .map(l -> new LineaSolicitudDTO(l.getId(), l.getProducto().getId(), l.getProducto().getItem().getCodigo(),
                        l.getItem().getCodigo(), l.getItem().getDescripcion(), l.getItem().getUnidad(),
                        Decimales.paraMostrar(l.getCantidad()), Decimales.paraMostrar(l.getCantidadDespachada()),
                        saldos ? existenciaRepository.saldosEnBodega(l.getItem().getId(), s.getBodegaOrigen().getId())
                                .stream()
                                .map(e -> new SaldoSlotDTO(e.getSlot().getId(), e.getSlot().getCodigo(),
                                        Decimales.paraMostrar(e.getCantidad())))
                                .toList() : List.of()))
                .toList();
        return new SolicitudMaterialDTO(s.getId(), s.getNumero(), s.getEstado(), s.getOrden().getId(),
                s.getOrden().getNumero(), BodegaDTO.de(s.getBodegaOrigen()), BodegaDTO.de(s.getFabrica()),
                s.getUsuarioCreacion(), s.getFechaCreacion(), s.getUsuarioDespacho(), s.getFechaDespacho(),
                s.getUsuarioRecepcion(), s.getFechaRecepcion(), s.getUsuarioAnulacion(), s.getFechaAnulacion(),
                s.getMotivoAnulacion(), lineas);
    }
}
