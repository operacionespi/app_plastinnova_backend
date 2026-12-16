package co.com.plast_innova.app_plastinnova_backend.modules.production.application.services;

import co.com.plast_innova.app_plastinnova_backend.modules.inventory.domain.ReservaInventario;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.repositories.ExistenciaRepository;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.repositories.ReservaInventarioRepository;
import co.com.plast_innova.app_plastinnova_backend.modules.material.application.dto.ComponenteDirectoDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.material.application.services.ListaMaterialesService;
import co.com.plast_innova.app_plastinnova_backend.modules.material.domain.Bodega;
import co.com.plast_innova.app_plastinnova_backend.modules.material.domain.Item;
import co.com.plast_innova.app_plastinnova_backend.modules.material.repositories.BodegaRepository;
import co.com.plast_innova.app_plastinnova_backend.modules.material.repositories.ItemRepository;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.AsignacionReservasDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.EstadoOrdenProduccion;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.OrdenProduccion;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.OrdenProduccionProducto;
import co.com.plast_innova.app_plastinnova_backend.modules.production.repositories.OrdenProduccionRepository;
import co.com.plast_innova.app_plastinnova_backend.shared.domain.Decimales;
import co.com.plast_innova.app_plastinnova_backend.shared.domain.FechaUtc;
import co.com.plast_innova.app_plastinnova_backend.shared.exception.BusinessRuleException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Componentes reservados por las órdenes de producción. Cada producto de una orden abierta reserva, por componente
 * directo de su lista de materiales y en la bodega de donde la lista lo consume (el almacén), lo que piden sus piezas
 * que aún no los consumen. Todo o nada: un componente queda reservado completo o no se reserva (lo que ya tenía no se
 * pierde). Las órdenes reservan por orden de llegada (creación); una orden programada puede liberar sus reservas para
 * que las tome otra. Una orden pasa a producción solo con todos sus componentes reservados ({@link #faltantes}).
 *
 * <p>Al despachar una solicitud de material, la reserva pasa del almacén a la fábrica del primer paso de la ruta
 * ({@link #trasladar}): lo reservado de un componente es la suma de las dos. El primer proceso consume en la fábrica,
 * primero lo reservado por su producto ({@link EntregaProcesoService}); lo que ya no se pide se libera
 * ({@link #ajustar}), primero lo que sigue en el almacén.
 */
@Service
@RequiredArgsConstructor
public class ReservaComponentesService {

    private final ReservaInventarioRepository reservaRepository;
    private final ExistenciaRepository existenciaRepository;
    private final ItemRepository itemRepository;
    private final BodegaRepository bodegaRepository;
    private final OrdenProduccionRepository ordenRepository;
    private final ListaMaterialesService listaMateriales;
    private final RutaProduccionService rutas;

    /**
     * Lo que un producto necesita de un componente para sus piezas que aún no lo consumen: se reserva en la bodega de la
     * lista de materiales y se consume en la fábrica del primer paso (null si la ruta no la indica).
     */
    public record Requerimiento(ComponenteDirectoDTO componente, Bodega bodega, Bodega fabrica,
                                BigDecimal cantidadPorUnidad, BigDecimal requerido) {

        /** La fábrica es otra bodega: el componente se despacha a ella con una solicitud de material. */
        public boolean seDespacha() {
            return fabrica != null && !fabrica.getId().equals(bodega.getId());
        }
    }

    /**
     * Botón «Asignar pendientes»: recorre las órdenes programadas y en producción de la más antigua a la más reciente y reserva cada
     * componente que les falte, si alcanza lo libre.
     */
    @Transactional
    public AsignacionReservasDTO asignarPendientes(String usuario) {
        return asignar(abiertas(), null, usuario);
    }

    /**
     * Una orden pide más componentes (se creó, se agregó un producto o se aumentó su cantidad): se asignan por orden de
     * llegada los componentes indicados, así la nueva no adelanta a las que esperaban.
     */
    @Transactional
    public void asignarPorLlegada(Collection<Integer> itemIds, String usuario) {
        if (!itemIds.isEmpty()) {
            asignar(abiertas(), Set.copyOf(itemIds), usuario);
        }
    }

    /** Reserva lo que le falte a una orden, sin respetar la fila: para reasignar lo liberado por otra. */
    @Transactional
    public AsignacionReservasDTO reservarOrden(OrdenProduccion orden, String usuario) {
        if (!orden.estaAbierta()) {
            throw new BusinessRuleException("La orden " + orden.getNumero() + " está "
                    + orden.getEstado().name().toLowerCase() + ": no reserva componentes.");
        }
        return asignar(List.of(orden), null, usuario);
    }

    /** Lo reservado por la orden vuelve a quedar libre. */
    @Transactional
    public void liberarOrden(OrdenProduccion orden) {
        reservaRepository.deleteAll(reservaRepository.findByOrdenProductoOrdenId(orden.getId()));
        reservaRepository.flush();
    }

    /** Lo reservado por el producto vuelve a quedar libre (antes de quitarlo de la orden). */
    @Transactional
    public void liberarProducto(OrdenProduccionProducto producto) {
        reservaRepository.deleteAll(reservaRepository.findByOrdenProductoId(producto.getId()));
        reservaRepository.flush();
    }

    /**
     * Las reservas del producto no pasan de lo que piden sus piezas en proceso: lo demás se libera (bajó la cantidad,
     * se consumió, terminó, la orden se cerró o el componente salió de la lista de materiales).
     */
    @Transactional
    public void ajustar(OrdenProduccionProducto producto) {
        Map<String, ReservaInventario> reservas = reservasDe(producto);
        // Lo que puede quedar reservado en cada bodega: primero lo que ya está en la fábrica, el resto en el almacén
        Map<String, BigDecimal> permitido = new HashMap<>();
        for (Requerimiento r : requerimientos(producto)) {
            BigDecimal requerido = r.requerido();
            if (r.seDespacha()) {
                String enFabrica = clave(r.componente().itemId(), r.fabrica().getId());
                BigDecimal queda = cantidad(reservas.get(enFabrica)).min(requerido);
                permitido.merge(enFabrica, queda, BigDecimal::add);
                requerido = requerido.subtract(queda);
            }
            permitido.merge(clave(r.componente().itemId(), r.bodega().getId()), requerido, BigDecimal::add);
        }
        for (Map.Entry<String, ReservaInventario> entrada : reservas.entrySet()) {
            ReservaInventario r = entrada.getValue();
            BigDecimal maximo = permitido.getOrDefault(entrada.getKey(), BigDecimal.ZERO);
            if (maximo.signum() <= 0) {
                reservaRepository.delete(r);
            } else if (r.getCantidad().compareTo(maximo) > 0) {
                r.setCantidad(maximo.setScale(Decimales.ESCALA));
            }
        }
        reservaRepository.flush();
    }

    /**
     * Despacho de una solicitud: la cantidad deja de estar reservada por el producto en el almacén y queda reservada en
     * la fábrica. Retorna lo que pasó (no más de lo que tenía reservado en el almacén). Quien llama ya bloqueó el ítem
     * y traslada las existencias.
     */
    public BigDecimal trasladar(OrdenProduccionProducto producto, Item item, Bodega almacen, Bodega fabrica,
                                BigDecimal cantidad, String usuario) {
        Map<String, ReservaInventario> reservas = reservasDe(producto);
        BigDecimal pasa = descontar(reservas.get(clave(item.getId(), almacen.getId())), cantidad);
        if (pasa.signum() > 0) {
            ReservaInventario destino = Optional.ofNullable(reservas.get(clave(item.getId(), fabrica.getId())))
                    .orElseGet(() -> {
                        ReservaInventario nueva = new ReservaInventario();
                        nueva.setOrdenProducto(producto);
                        nueva.setItem(item);
                        nueva.setBodega(fabrica);
                        nueva.setCantidad(BigDecimal.ZERO);
                        return nueva;
                    });
            destino.setCantidad(destino.getCantidad().add(pasa).setScale(Decimales.ESCALA));
            destino.setUsuario(usuario);
            destino.setFecha(FechaUtc.ahora());
            reservaRepository.saveAndFlush(destino);
        }
        return pasa;
    }

    /**
     * Productos de la orden que consumen componentes y no tienen fábrica en el primer paso de su ruta, como
     * «ÍTEM (ruta R, paso P)» o «ÍTEM (sin ruta)». Vacío: todos saben dónde consumir.
     */
    public List<String> sinFabrica(OrdenProduccion orden) {
        List<String> sinFabrica = new ArrayList<>();
        for (OrdenProduccionProducto producto : orden.getProductos()) {
            if (producto.terminado() || rutas.fabricaDeConsumo(producto).isPresent()
                    || listaMateriales.componentesDirectos(producto.getItem().getCodigo()).stream()
                    .noneMatch(c -> c.bodega() != null)) {
                continue;
            }
            sinFabrica.add(producto.getItem().getCodigo() + (producto.getRuta() == null ? " (sin ruta)"
                    : " (ruta " + producto.getRuta().getNombre() + ", paso "
                    + producto.primeraEtapa().getEtapa().getNombre() + ")"));
        }
        return sinFabrica;
    }

    /**
     * Componentes que la orden aún no tiene reservados completos, como «OP · componente en bodega: faltan N». Vacío:
     * puede iniciar o seguir en producción.
     */
    public List<String> faltantes(OrdenProduccion orden) {
        List<String> faltantes = new ArrayList<>();
        for (OrdenProduccionProducto producto : orden.getProductos()) {
            Map<String, ReservaInventario> reservas = reservasDe(producto);
            for (Requerimiento r : requerimientos(producto)) {
                BigDecimal falta = r.requerido().subtract(reservado(r, reservas));
                if (falta.signum() > 0) {
                    faltantes.add(producto.getItem().getCodigo() + " · " + r.componente().codigo() + " en "
                            + r.bodega().getCodigo() + ": faltan " + Decimales.paraMostrar(falta));
                }
            }
        }
        return faltantes;
    }

    /** Lo que el producto tiene reservado del componente: en el almacén más lo que ya pasó a la fábrica. */
    public static BigDecimal reservado(Requerimiento r, Map<String, ReservaInventario> reservas) {
        BigDecimal enAlmacen = cantidad(reservas.get(clave(r.componente().itemId(), r.bodega().getId())));
        return r.seDespacha() ? enAlmacen.add(enFabrica(r, reservas)) : enAlmacen;
    }

    /** Lo que el producto tiene reservado del componente en la fábrica (cero si no se despacha). */
    public static BigDecimal enFabrica(Requerimiento r, Map<String, ReservaInventario> reservas) {
        return r.seDespacha() ? cantidad(reservas.get(clave(r.componente().itemId(), r.fabrica().getId())))
                : BigDecimal.ZERO;
    }

    /** Reservas del producto por ítem y bodega. */
    public Map<String, ReservaInventario> reservasDe(OrdenProduccionProducto producto) {
        Map<String, ReservaInventario> reservas = new HashMap<>();
        reservaRepository.findByOrdenProductoId(producto.getId())
                .forEach(r -> reservas.put(clave(r.getItem().getId(), r.getBodega().getId()), r));
        return reservas;
    }

    /**
     * Consumo: descuenta de la reserva del producto hasta la cantidad indicada y retorna lo que descontó; el resto sale
     * de lo libre. Quien llama ya bloqueó el ítem.
     */
    public BigDecimal descontar(ReservaInventario reserva, BigDecimal cantidad) {
        if (reserva == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal descontado = reserva.getCantidad().min(cantidad);
        BigDecimal queda = reserva.getCantidad().subtract(descontado);
        if (queda.signum() > 0) {
            reserva.setCantidad(queda);
        } else {
            reservaRepository.delete(reserva);
        }
        reservaRepository.flush();
        return descontado;
    }

    /**
     * Componentes directos del producto que se consumen de una bodega, agrupados por ítem y bodega, con lo que piden
     * sus piezas que aún no los consumen (cero si el producto terminó o la orden se cerró).
     */
    public List<Requerimiento> requerimientos(OrdenProduccionProducto producto) {
        boolean enCurso = producto.getOrden().estaAbierta() && !producto.terminado();
        BigDecimal piezas = BigDecimal.valueOf(enCurso ? producto.porConsumir() : 0);
        Bodega fabrica = rutas.fabricaDeConsumo(producto).orElse(null);
        Map<String, Optional<Bodega>> bodegas = new HashMap<>();
        Map<String, Requerimiento> agrupados = new LinkedHashMap<>();
        for (ComponenteDirectoDTO c : listaMateriales.componentesDirectos(producto.getItem().getCodigo())) {
            if (c.bodega() == null) {
                continue;
            }
            Optional<Bodega> bodega = bodegas.computeIfAbsent(c.bodega(), bodegaRepository::findByCodigo);
            if (bodega.isEmpty()) {
                continue;
            }
            agrupados.merge(clave(c.itemId(), bodega.get().getId()),
                    new Requerimiento(c, bodega.get(), fabrica, c.cantidadPorUnidad(),
                            c.cantidadPorUnidad().multiply(piezas)),
                    (a, b) -> new Requerimiento(a.componente(), a.bodega(), a.fabrica(),
                            a.cantidadPorUnidad().add(b.cantidadPorUnidad()), a.requerido().add(b.requerido())));
        }
        return List.copyOf(agrupados.values());
    }

    private AsignacionReservasDTO asignar(List<OrdenProduccion> ordenes, Set<Integer> soloItems, String usuario) {
        Map<OrdenProduccionProducto, List<Requerimiento>> porProducto = new LinkedHashMap<>();
        Set<Integer> ids = new TreeSet<>();
        for (OrdenProduccion orden : ordenes) {
            for (OrdenProduccionProducto producto : orden.getProductos()) {
                List<Requerimiento> requerimientos = requerimientos(producto).stream()
                        .filter(r -> soloItems == null || soloItems.contains(r.componente().itemId()))
                        .toList();
                porProducto.put(producto, requerimientos);
                requerimientos.forEach(r -> ids.add(r.componente().itemId()));
            }
        }
        // Bloqueo de todos los ítems en orden de id, igual que el consumo: dos asignaciones se hacen en fila
        Map<Integer, Item> bloqueados = new HashMap<>();
        ids.forEach(id -> bloqueados.put(id, itemRepository.bloquear(id).orElseThrow()));

        int reservados = 0;
        List<String> pendientes = new ArrayList<>();
        Set<String> ordenesPendientes = new TreeSet<>();
        for (Map.Entry<OrdenProduccionProducto, List<Requerimiento>> entrada : porProducto.entrySet()) {
            OrdenProduccionProducto producto = entrada.getKey();
            Map<String, ReservaInventario> actuales = reservasDe(producto);
            for (Requerimiento r : entrada.getValue()) {
                ReservaInventario actual = actuales.get(clave(r.componente().itemId(), r.bodega().getId()));
                BigDecimal falta = r.requerido().subtract(reservado(r, actuales));
                if (falta.signum() <= 0) {
                    continue;
                }
                BigDecimal libre = existenciaRepository.totalEnBodega(r.componente().itemId(), r.bodega().getId())
                        .subtract(reservaRepository.totalReservado(r.componente().itemId(), r.bodega().getId(), null));
                if (libre.compareTo(falta) < 0) {
                    pendientes.add(producto.getOrden().getNumero() + " · " + r.componente().codigo() + " en "
                            + r.bodega().getCodigo() + ": faltan " + Decimales.paraMostrar(falta) + ", hay "
                            + Decimales.paraMostrar(libre.max(BigDecimal.ZERO)) + " libres");
                    ordenesPendientes.add(producto.getOrden().getNumero());
                    continue;
                }
                ReservaInventario reserva = actual != null ? actual : new ReservaInventario();
                reserva.setOrdenProducto(producto);
                reserva.setItem(bloqueados.get(r.componente().itemId()));
                reserva.setBodega(r.bodega());
                reserva.setCantidad(cantidad(actual).add(falta).setScale(Decimales.ESCALA));
                reserva.setUsuario(usuario);
                reserva.setFecha(FechaUtc.ahora());
                reservaRepository.saveAndFlush(reserva);
                reservados++;
            }
        }
        return new AsignacionReservasDTO(reservados, pendientes.size(), List.copyOf(ordenesPendientes), pendientes);
    }

    private List<OrdenProduccion> abiertas() {
        return ordenRepository.findByEstadoInOrderByFechaCreacionAscIdAsc(
                List.of(EstadoOrdenProduccion.PROGRAMADA, EstadoOrdenProduccion.EN_PRODUCCION));
    }

    static String clave(Integer itemId, Integer bodegaId) {
        return itemId + "@" + bodegaId;
    }

    private static BigDecimal cantidad(ReservaInventario reserva) {
        return reserva == null ? BigDecimal.ZERO : reserva.getCantidad();
    }
}
