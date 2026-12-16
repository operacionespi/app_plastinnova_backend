package co.com.plast_innova.app_plastinnova_backend.modules.production;

import co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.dto.ExistenciaDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.dto.MovimientoDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.dto.MovimientoRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.dto.SlotRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.services.InventarioService;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.services.ReservaInventarioService;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.services.SlotService;
import co.com.plast_innova.app_plastinnova_backend.modules.inventory.domain.TipoMovimientoInventario;
import co.com.plast_innova.app_plastinnova_backend.modules.material.application.services.CargaListaMaterialesService;
import co.com.plast_innova.app_plastinnova_backend.modules.order.application.dto.CambioEstadoDetalleRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.order.application.services.PedidoService;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.AsignacionItemsRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.AsignacionReservasDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.BajaProcesoRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.CantidadProductoRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.ComponenteOrdenDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.DespachoSolicitudRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.EntregaProcesoRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.EtapaProductoDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.LineaOrdenDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.OrdenProduccionDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.OrdenProduccionResumenDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.OrdenProduccionRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.ProductoOrdenDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.ProductoOrdenRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.PasoRutaRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.ProcesosFabricaRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.RutaProduccionRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.SolicitudMaterialDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.VinculoLineaRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.services.EntregaProcesoService;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.services.OrdenProduccionService;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.services.FabricaService;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.services.RutaProduccionService;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.services.SolicitudMaterialService;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.EstadoOrdenProduccion;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.EstadoSolicitudMaterial;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.TipoEntregaProceso;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.TipoHistorialOrden;
import co.com.plast_innova.app_plastinnova_backend.shared.exception.BusinessRuleException;
import co.com.plast_innova.app_plastinnova_backend.shared.exception.ResourceNotFoundException;
import co.com.plast_innova.app_plastinnova_backend.support.PruebaIntegracion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Órdenes de producción contra SQL Server real. Lista: IT-PT1 = 2 × LAM/IT (1A001) + 0.5 kg RESINA-IT (1A013);
 * IT-PT2 no tiene componentes y sigue la ruta «Sin resina». El producto terminado de las líneas nacionales entra a
 * 1P004. La fábrica 1F001 hace los procesos de las rutas y consume los componentes en el primer paso.
 */
@SpringBootTest
class OrdenProduccionIntegrationTest extends PruebaIntegracion {

    private static final String BODEGAS = """
            f150_id,f150_descripcion,f150_descripcion_corta
            1A001,Almacen semiterminado,Almacen1
            1P003,Despacho internacional,DespInt
            1P004,Despacho nacional,DespNal
            1A013,Almacen de resina,Almacen13
            1F001,Fabrica IT,Fabrica1
            """;
    private static final String ITEMS = """
            f120_id,f120_referencia,f120_descripcion,f120_id_tipo_inv_serv,f120_id_unidad_inventario
            1,IT-PT1,Lámpara IT,ProductoTerminado,Und
            4,IT-PT2,Aro IT,ProductoTerminado,Und
            2,LAM/IT,Lámina IT,Semiterminado,Und
            3,RESINA-IT,Resina IT,MateriaPrima,Kg
            """;
    private static final String LISTA = """
            Secuencia,Item_Padre,Item_Hijo,Cantidad_Hijo,Id_Operacion,Bodega
            1,IT-PT1,LAM/IT,2,,1A001
            2,IT-PT1,RESINA-IT,0.5,,1A013
            """;
    private static final String USUARIO = "admin@plast-innova.com.co";
    private static final String ALMACENISTA_SIN_BODEGAS = "it-almacenista-sin@plast-innova.com.co";
    private static final String ALMACENISTA = "it-almacenista@plast-innova.com.co";
    private static final String OPERADOR_FABRICA = "it-operador@plast-innova.com.co";

    @Autowired private CargaListaMaterialesService cargaListaService;
    @Autowired private SlotService slotService;
    @Autowired private InventarioService inventarioService;
    @Autowired private ReservaInventarioService reservaService;
    @Autowired private OrdenProduccionService ordenService;
    @Autowired private EntregaProcesoService entregaService;
    @Autowired private RutaProduccionService rutaService;
    @Autowired private FabricaService fabricaService;
    @Autowired private SolicitudMaterialService solicitudService;
    @Autowired private PedidoService pedidoService;
    @Autowired private JdbcTemplate jdbc;

    private int a1;
    private int r1;
    private int pt;

    @BeforeEach
    void preparar() {
        limpiar();
        cargaListaService.cargar(BODEGAS.getBytes(StandardCharsets.UTF_8), ITEMS.getBytes(StandardCharsets.UTF_8),
                LISTA.getBytes(StandardCharsets.UTF_8), USUARIO);
        a1 = slotService.crear(new SlotRequestDTO(bodega("1A001"), "A-01", null, null)).id();
        r1 = slotService.crear(new SlotRequestDTO(bodega("1A013"), "R-01", null, null)).id();
        pt = slotService.crear(new SlotRequestDTO(bodega("1P004"), "P-01", null, null)).id();
        jdbc.update("INSERT INTO Cliente (filemaker_id, razon_social) VALUES ('IT Cliente', 'IT Cliente')");
        jdbc.update("INSERT INTO Producto (filemaker_id, sku, nombre) VALUES ('IT-PT1', 'IT-PT1', 'IT-PT1')");
        jdbc.update("INSERT INTO Producto (filemaker_id, sku, nombre) VALUES ('IT-PT2', 'IT-PT2', 'IT-PT2')");
        jdbc.update("INSERT INTO Producto (filemaker_id, sku, nombre) VALUES ('IT-OTRO', 'IT-OTRO', 'Otro')");
    }

    @AfterEach
    void limpiar() {
        jdbc.update("DELETE FROM Usuario_Bodega");
        jdbc.update("DELETE FROM Usuario WHERE email LIKE 'it-%'");
        for (String tabla : List.of("Reserva_Inventario", "Movimiento_Inventario", "Solicitud_Material_Linea",
                "Solicitud_Material", "Remision_Linea", "Remision",
                "Entrega_Proceso", "Historial_Orden_Produccion", "Orden_Produccion_Linea", "Orden_Produccion_Etapa",
                "Orden_Produccion_Producto", "Orden_Produccion", "Item_Ruta", "Ruta_Produccion_Etapa", "Fabrica_Proceso",
                "Ruta_Produccion", "Historial_Estado_Detalle",
                "Historial_Estado_Pedido", "Pedido_Detalle", "Pedido", "Cliente", "Producto", "Existencia", "Slot",
                "Lista_Material", "Item", "Bodega", "Carga_Lista_Materiales")) {
            jdbc.update("DELETE FROM " + tabla);
        }
    }

    @Test
    void lasPiezasAvanzanPorEntregasEntreProcesosYLasLineasLasSiguen() {
        mover("LAM/IT", a1, "20");
        mover("RESINA-IT", r1, "2");
        mover("IT-PT1", pt, "1");
        int f1 = fabrica();
        rutaService.asignar(rutaService.crear(new RutaProduccionRequestDTO("Sin resina", null,
                List.of(paso("SOLICITADO", f1), paso("EN_ENSAMBLE", f1), paso("CALIDAD", f1)), null)).id(),
                new AsignacionItemsRequestDTO(List.of("IT-PT2")));
        rutaCompleta(f1);
        long p1 = pedido("IT-P1");
        long l1 = linea(p1, 1, "IT-PT1", 6);
        long l2 = linea(p1, 2, "IT-PT2", 4);
        long p2 = pedido("IT-P2");
        long l3 = linea(p2, 1, "IT-PT1", 4);
        linea(p2, 2, "IT-OTRO", 4);
        reservaService.comprometer(p2, USUARIO); // la unidad en bodega queda para P2

        // Pendientes de los dos pedidos: a P2 le faltan 3; IT-OTRO no está en el maestro de ítems
        Map<Long, LineaOrdenDTO> pendientes = ordenService.lineasPendientes("IT-P", PageRequest.of(0, 20)).getContent()
                .stream().collect(Collectors.toMap(LineaOrdenDTO::detalleId, l -> l));
        assertEquals(6, pendientes.get(l1).cantidad());
        assertEquals(3, pendientes.get(l3).cantidad());
        assertTrue(pendientes.values().stream().anyMatch(l -> "IT-OTRO".equals(l.itemCodigo())
                && l.motivo().contains("no está en el maestro")), pendientes.toString());

        OrdenProduccionDTO orden = ordenService.crear(new OrdenProduccionRequestDTO(null, "Lote de prueba", List.of(
                new ProductoOrdenRequestDTO("IT-PT1", 10, null,
                        List.of(new VinculoLineaRequestDTO(l1, 6), new VinculoLineaRequestDTO(l3, 3))),
                new ProductoOrdenRequestDTO("IT-PT2", null, null, List.of(new VinculoLineaRequestDTO(l2, 4))))), USUARIO);
        assertTrue(orden.numero().matches("OP-\\d{6}"), orden.numero());
        assertEquals("ALMACEN1", orden.etapaRecepcion().codigo());
        ProductoOrdenDTO pt1 = producto(orden, "IT-PT1");
        ProductoOrdenDTO pt2 = producto(orden, "IT-PT2");
        assertEquals(Map.of("SOLICITADO", 10, "EN_ENSAMBLE", 0, "RESINA", 0, "CALIDAD", 0), piezas(pt1));
        assertEquals("1F001", pt1.fabricaConsumo());
        assertEquals(List.of("SOLICITADO", "EN_ENSAMBLE", "CALIDAD"),
                pt2.etapas().stream().map(e -> e.etapa().codigo()).toList());
        assertEquals("Sin resina", pt2.ruta());
        assertEquals(4, pt2.cantidad());
        assertEquals(1, pt1.porAsignar());
        assertEquals(List.of("LAM/IT", "RESINA-IT"), pt1.componentes().stream().map(ComponenteOrdenDTO::codigo).toList());
        assertEquals("1P004", pt1.bodegaDestino());
        // Al crearla reserva los componentes que alcanzan completos: las 20 láminas sí, los 5 kg de resina no
        assertEquals(new BigDecimal("20"), pt1.componentes().get(0).reservado());
        assertTrue(pt1.componentes().get(0).reservadoCompleto());
        assertEquals(BigDecimal.ZERO, pt1.componentes().get(1).reservado());
        assertFalse(pt1.componentes().get(1).reservadoCompleto());
        assertEquals("SOLICITADO", codigoEstadoLinea(l1));
        assertTrue(ordenService.lineasPendientes("IT-P", PageRequest.of(0, 20)).getContent().stream()
                .noneMatch(l -> l.detalleId().equals(l1)));

        // Programada: sin todos los componentes reservados no inicia ni admite entregas
        assertEquals(EstadoOrdenProduccion.PROGRAMADA, orden.estado());
        assertFalse(orden.componentesReservados());
        BusinessRuleException sinIniciar = assertThrows(BusinessRuleException.class,
                () -> entregar(orden.id(), pt1.id(), "SOLICITADO", "EN_ENSAMBLE", 1, null));
        assertTrue(sinIniciar.getMessage().contains("está programada"), sinIniciar.getMessage());
        BusinessRuleException incompleta = assertThrows(BusinessRuleException.class,
                () -> ordenService.iniciarProduccion(orden.id(), USUARIO));
        assertTrue(incompleta.getMessage().contains("IT-PT1 · RESINA-IT en 1A013: faltan 5"), incompleta.getMessage());

        // Programada ya puede pedir lo reservado: solo las láminas, para la fábrica del primer paso
        OrdenProduccionDTO conSolicitud = ordenService.solicitarMaterial(orden.id(), USUARIO);
        assertEquals(1, conSolicitud.solicitudes().size());
        SolicitudMaterialDTO laminas = conSolicitud.solicitudes().getFirst();
        assertTrue(laminas.numero().matches("SOL-\\d{6}"), laminas.numero());
        assertEquals(EstadoSolicitudMaterial.PENDIENTE, laminas.estado());
        assertEquals("1A001", laminas.bodegaOrigen().codigo());
        assertEquals("1F001", laminas.fabrica().codigo());
        assertEquals(List.of("LAM/IT"), laminas.lineas().stream().map(l -> l.itemCodigo()).toList());
        assertEquals(new BigDecimal("20"), laminas.lineas().getFirst().cantidad());
        BusinessRuleException todoPedido = assertThrows(BusinessRuleException.class,
                () -> ordenService.solicitarMaterial(orden.id(), USUARIO));
        assertTrue(todoPedido.getMessage().contains("Faltan por reservar: IT-PT1 · RESINA-IT en 1A013"),
                todoPedido.getMessage());

        // Llega la resina que falta: se reserva, se pide aparte (otro almacén) y la orden inicia
        mover("RESINA-IT", r1, "3");
        assertTrue(ordenService.reservarComponentes(orden.id(), USUARIO).componentesReservados());
        OrdenProduccionDTO dosSolicitudes = ordenService.solicitarMaterial(orden.id(), USUARIO);
        assertEquals(2, dosSolicitudes.solicitudes().size());
        SolicitudMaterialDTO resina = dosSolicitudes.solicitudes().getFirst();
        assertEquals("1A013", resina.bodegaOrigen().codigo());
        assertEquals(new BigDecimal("5"), resina.lineas().getFirst().cantidad());
        OrdenProduccionDTO iniciada = ordenService.iniciarProduccion(orden.id(), USUARIO);
        assertEquals(EstadoOrdenProduccion.EN_PRODUCCION, iniciada.estado());
        assertEquals(TipoHistorialOrden.INICIO_PRODUCCION, iniciada.historial().getFirst().tipo());
        assertThrows(BusinessRuleException.class, () -> ordenService.iniciarProduccion(orden.id(), USUARIO));

        // La línea no se reporta por separado, ni otra orden la toma
        BusinessRuleException separada = assertThrows(BusinessRuleException.class, () -> pedidoService
                .transicionarEstadoDetalle(l1, new CambioEstadoDetalleRequestDTO(estado("EN_ENSAMBLE"), 6, null), USUARIO));
        assertTrue(separada.getMessage().contains("sigue a la orden de producción " + orden.numero()), separada.getMessage());
        BusinessRuleException tomada = assertThrows(BusinessRuleException.class, () -> ordenService.crear(
                new OrdenProduccionRequestDTO(null, null, List.of(new ProductoOrdenRequestDTO("IT-PT1", 2, null,
                        List.of(new VinculoLineaRequestDTO(l1, 1))))), USUARIO));
        assertTrue(tomada.getMessage().contains("ya la atiende la orden " + orden.numero()), tomada.getMessage());

        // Sin el material en la fábrica, el primer proceso no entrega
        BusinessRuleException sinMaterial = assertThrows(BusinessRuleException.class,
                () -> entregar(orden.id(), pt1.id(), "SOLICITADO", "EN_ENSAMBLE", 1, null));
        assertTrue(sinMaterial.getMessage().contains("LAM/IT en 1F001: requiere 2 y hay 0 reservadas"),
                sinMaterial.getMessage());

        // El almacén despacha completo: las láminas y su reserva pasan a la fábrica
        long lineaLaminas = laminas.lineas().getFirst().id();
        assertEquals(new BigDecimal("20"), solicitudService.obtener(laminas.id(), USUARIO).lineas().getFirst().saldos()
                .getFirst().cantidad());
        assertThrows(BusinessRuleException.class, () -> solicitudService.recibir(laminas.id(), USUARIO));
        BusinessRuleException otroSlot = assertThrows(BusinessRuleException.class, () -> solicitudService.despachar(
                laminas.id(), new DespachoSolicitudRequestDTO(List.of(
                        new DespachoSolicitudRequestDTO.SlotLinea(lineaLaminas, r1))), USUARIO));
        assertTrue(otroSlot.getMessage().contains("no es de 1A001"), otroSlot.getMessage());
        SolicitudMaterialDTO despachada = solicitudService.despachar(laminas.id(), new DespachoSolicitudRequestDTO(
                List.of(new DespachoSolicitudRequestDTO.SlotLinea(lineaLaminas, a1))), USUARIO);
        assertEquals(EstadoSolicitudMaterial.DESPACHADA, despachada.estado());
        assertEquals(new BigDecimal("20"), despachada.lineas().getFirst().cantidadDespachada());
        assertEquals(BigDecimal.ZERO, saldo("LAM/IT", "A-01"));
        assertEquals(new BigDecimal("20"), saldo("LAM/IT", "PRODUCCION"));
        ComponenteOrdenDTO enFabrica = producto(ordenService.obtener(orden.id()), "IT-PT1").componentes().get(0);
        assertEquals(new BigDecimal("20"), enFabrica.reservado());
        assertEquals(new BigDecimal("20"), enFabrica.reservadoEnFabrica());
        assertTrue(enFabrica.reservadoCompleto());
        assertThrows(BusinessRuleException.class, () -> solicitudService.despachar(laminas.id(), null, USUARIO));
        assertTrue(ordenService.obtener(orden.id()).movimientos().stream()
                .anyMatch(m -> laminas.numero().equals(m.numeroSolicitudMaterial())
                        && m.tipo() == TipoMovimientoInventario.TRASLADO));

        // Sin la resina en la fábrica tampoco entrega; al despacharla sí. La fábrica confirma la recepción
        BusinessRuleException sinResina = assertThrows(BusinessRuleException.class,
                () -> entregar(orden.id(), pt1.id(), "SOLICITADO", "EN_ENSAMBLE", 1, null));
        assertTrue(sinResina.getMessage().contains("RESINA-IT en 1F001"), sinResina.getMessage());

        // Bodegas por usuario: el almacenista sin bodegas no ve nada; con 1A013 solo la resina, que despacha. El
        // operador de 1F001 ve las dos y confirma la recepción; el almacenista no, la fábrica no es suya
        usuario(ALMACENISTA_SIN_BODEGAS, "ALMACENISTA");
        usuario(ALMACENISTA, "ALMACENISTA", "1A013");
        usuario(OPERADOR_FABRICA, "OPERADOR", "1F001");
        assertEquals(0, solicitudService.listar("", null, null, null, PageRequest.of(0, 10),
                ALMACENISTA_SIN_BODEGAS).getTotalElements());
        assertEquals(List.of(resina.numero()), numeros(ALMACENISTA));
        assertEquals(List.of(laminas.numero(), resina.numero()), numeros(OPERADOR_FABRICA));
        assertEquals(2, solicitudService.listar("", null, null, null, PageRequest.of(0, 10), USUARIO)
                .getTotalElements());
        assertThrows(ResourceNotFoundException.class, () -> solicitudService.obtener(laminas.id(), ALMACENISTA));
        assertEquals(resina.numero(), solicitudService.obtener(resina.id(), ALMACENISTA).numero());
        assertThrows(AccessDeniedException.class, () -> solicitudService.despachar(resina.id(), null,
                OPERADOR_FABRICA));
        assertThrows(AccessDeniedException.class, () -> solicitudService.recibir(laminas.id(), ALMACENISTA));
        solicitudService.despachar(resina.id(), null, ALMACENISTA);
        assertEquals(EstadoSolicitudMaterial.RECIBIDA, solicitudService.recibir(laminas.id(), OPERADOR_FABRICA)
                .estado());
        assertEquals(1, solicitudService.listar("", List.of(EstadoSolicitudMaterial.RECIBIDA), bodega("1A001"), null,
                PageRequest.of(0, 10), USUARIO).getTotalElements());
        assertEquals(List.of(resina.numero()), solicitudService.listar(orden.numero(),
                List.of(EstadoSolicitudMaterial.DESPACHADA), null, f1, PageRequest.of(0, 10), USUARIO).getContent()
                .stream().map(SolicitudMaterialDTO::numero).toList());

        // Entregas parciales: cada línea toma las piezas más avanzadas que quedan y va en la más atrasada. Al salir
        // del primer proceso las piezas consumen sus componentes en la fábrica
        OrdenProduccionDTO consumida = entregar(orden.id(), pt1.id(), "SOLICITADO", "EN_ENSAMBLE", 10, null);
        assertEquals(10, producto(consumida, "IT-PT1").piezasConsumidas());
        assertEquals(BigDecimal.ZERO, saldo("LAM/IT", "PRODUCCION"));
        assertEquals(BigDecimal.ZERO, saldo("RESINA-IT", "PRODUCCION"));
        assertEquals(BigDecimal.ZERO, producto(consumida, "IT-PT1").componentes().get(0).reservado());
        OrdenProduccionDTO parcial = entregar(orden.id(), pt1.id(), "EN_ENSAMBLE", "RESINA", 7, null);
        assertEquals(Map.of("SOLICITADO", 0, "EN_ENSAMBLE", 3, "RESINA", 7, "CALIDAD", 0), piezas(producto(parcial, "IT-PT1")));
        assertEquals("RESINA", codigoEstadoLinea(l1));
        assertEquals("EN_ENSAMBLE", codigoEstadoLinea(l3));
        assertEquals(3, jdbc.queryForObject("SELECT cantidad_procesada FROM Pedido_Detalle WHERE id = ?", Integer.class, l3));
        BusinessRuleException salto = assertThrows(BusinessRuleException.class,
                () -> entregar(orden.id(), pt1.id(), "EN_ENSAMBLE", "CALIDAD", 1, null));
        assertTrue(salto.getMessage().contains("no puede saltarse"), salto.getMessage());
        assertThrows(BusinessRuleException.class, () -> entregar(orden.id(), pt1.id(), "RESINA", "CALIDAD", 8, null));
        assertThrows(BusinessRuleException.class, () -> entregar(orden.id(), pt1.id(), "RESINA", "ALMACEN1", 1, null));

        // Calidad devuelve piezas a Resina: solo con motivo
        entregar(orden.id(), pt1.id(), "RESINA", "CALIDAD", 7, null);
        assertThrows(BusinessRuleException.class, () -> entregar(orden.id(), pt1.id(), "CALIDAD", "RESINA", 2, null));
        entregar(orden.id(), pt1.id(), "CALIDAD", "RESINA", 2, "Burbujas en la resina");

        OrdenProduccionDTO recibida = entregar(orden.id(), pt1.id(), "CALIDAD", "ALMACEN1", 5, null);
        assertEquals(5, producto(recibida, "IT-PT1").cantidadRecibida());
        assertEquals(new BigDecimal("5"), saldo("IT-PT1", "PRODUCCION"));
        // Las 5 son para P1 (primera en asignarse); su pieza que falta está en Resina
        assertEquals(new BigDecimal("5"), reservaService.reservasPedido(p1).lineas().stream()
                .filter(l -> l.detalleId().equals(l1)).findFirst().orElseThrow().reservada());
        assertEquals("RESINA", codigoEstadoLinea(l1));

        // Baja de una pieza en Ensamble: sale de la orden; sus componentes ya se consumieron en el primer proceso
        assertThrows(BusinessRuleException.class, () -> entregaService.darDeBaja(orden.id(),
                new BajaProcesoRequestDTO(pt1.id(), estado("EN_ENSAMBLE"), 4, "Rota"), USUARIO));
        OrdenProduccionDTO baja = entregaService.darDeBaja(orden.id(),
                new BajaProcesoRequestDTO(pt1.id(), estado("EN_ENSAMBLE"), 1, "Se partió el aro"), USUARIO);
        assertEquals(1, producto(baja, "IT-PT1").cantidadBaja());
        assertEquals(10, producto(baja, "IT-PT1").piezasConsumidas());
        assertEquals(TipoEntregaProceso.BAJA, baja.entregas().getFirst().tipo());

        // IT-PT2 no pasa por Resina; al llegar al almacén su línea queda comprometida y deja de seguir la orden
        entregar(orden.id(), pt2.id(), "SOLICITADO", "EN_ENSAMBLE", 4, null);
        assertThrows(BusinessRuleException.class, () -> entregar(orden.id(), pt2.id(), "EN_ENSAMBLE", "RESINA", 4, null));
        entregar(orden.id(), pt2.id(), "EN_ENSAMBLE", "CALIDAD", 4, null);
        OrdenProduccionDTO aros = entregar(orden.id(), pt2.id(), "CALIDAD", "ALMACEN1", 4, null);
        assertTrue(producto(aros, "IT-PT2").terminado());
        assertEquals(EstadoOrdenProduccion.EN_PRODUCCION, aros.estado());
        assertEquals("ALMACEN1", codigoEstadoLinea(l2));
        assertTrue(producto(aros, "IT-PT2").lineas().stream().noneMatch(LineaOrdenDTO::activa));

        // El resto de IT-PT1 llega al almacén: completa P1 y P2 y la orden termina
        entregar(orden.id(), pt1.id(), "EN_ENSAMBLE", "RESINA", 2, null);
        entregar(orden.id(), pt1.id(), "RESINA", "CALIDAD", 4, null);
        OrdenProduccionDTO terminada = entregar(orden.id(), pt1.id(), "CALIDAD", "ALMACEN1", 4, null);
        assertEquals(EstadoOrdenProduccion.TERMINADA, terminada.estado());
        assertEquals(new BigDecimal("0"), saldo("LAM/IT", "A-01"));
        assertEquals(new BigDecimal("0"), saldo("RESINA-IT", "R-01"));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM Reserva_Inventario WHERE orden_produccion_producto_id IS NOT NULL", Integer.class));
        assertEquals(new BigDecimal("6"), reservaService.reservasPedido(p1).lineas().stream()
                .filter(l -> l.detalleId().equals(l1)).findFirst().orElseThrow().reservada());
        assertEquals(new BigDecimal("4"), reservaService.reservasPedido(p2).lineas().getFirst().reservada());
        assertEquals("ALMACEN1", codigoEstadoLinea(l1));
        assertEquals("ALMACEN1", codigoEstadoLinea(l3));
        assertTrue(terminada.movimientos().stream().allMatch(m -> orden.numero().equals(m.numeroOrdenProduccion())));
        assertThrows(BusinessRuleException.class, () -> entregar(orden.id(), pt1.id(), "SOLICITADO", "EN_ENSAMBLE", 1, null));

        assertEquals(1, ordenService.listar("IT-P2", null, null, PageRequest.of(0, 10)).getTotalElements());
        assertEquals(1, ordenService.listar("IT-PT2", null, null, PageRequest.of(0, 10)).getTotalElements());
    }

    @Test
    void cantidadesProductosYAnulacion() {
        mover("LAM/IT", a1, "16");
        mover("RESINA-IT", r1, "4");
        rutaCompleta(fabrica());
        long p1 = pedido("IT-P1");
        long l1 = linea(p1, 1, "IT-PT1", 5);
        OrdenProduccionDTO orden = ordenService.crear(new OrdenProduccionRequestDTO(null, null, List.of(
                new ProductoOrdenRequestDTO("IT-PT1", null, null, List.of(new VinculoLineaRequestDTO(l1, 5))),
                new ProductoOrdenRequestDTO("LAM/IT", 3, null, null),
                new ProductoOrdenRequestDTO("RESINA-IT", 3, null, null))), USUARIO);
        // Un semiterminado entra por defecto a la bodega donde lo consume la lista
        assertEquals("1A001", producto(orden, "LAM/IT").bodegaDestino());
        assertEquals("1A013", producto(orden, "RESINA-IT").bodegaDestino());
        long pt1 = producto(orden, "IT-PT1").id();

        BusinessRuleException reducir = assertThrows(BusinessRuleException.class,
                () -> ordenService.cambiarCantidad(orden.id(), pt1, new CantidadProductoRequestDTO(4), USUARIO));
        assertTrue(reducir.getMessage().contains("esperan 5 piezas"), reducir.getMessage());
        OrdenProduccionDTO mas = ordenService.cambiarCantidad(orden.id(), pt1, new CantidadProductoRequestDTO(8), USUARIO);
        assertEquals(8, piezas(producto(mas, "IT-PT1")).get("SOLICITADO"));
        assertThrows(BusinessRuleException.class, () -> ordenService.quitarProducto(orden.id(), pt1, USUARIO));
        assertEquals(2, ordenService.quitarProducto(orden.id(), producto(orden, "RESINA-IT").id(), USUARIO)
                .productos().size());

        // Un vínculo por línea y producto de su mismo ítem
        assertThrows(BusinessRuleException.class, () -> ordenService.agregarProducto(orden.id(),
                new ProductoOrdenRequestDTO("IT-PT1", 2, null, null), USUARIO));

        // Con las 8 piezas reservadas inicia; en producción no libera componentes ni crece sin que alcancen
        assertEquals(EstadoOrdenProduccion.EN_PRODUCCION, ordenService.iniciarProduccion(orden.id(), USUARIO).estado());
        BusinessRuleException liberar = assertThrows(BusinessRuleException.class,
                () -> ordenService.liberarComponentes(orden.id(), USUARIO));
        assertTrue(liberar.getMessage().contains("está en producción"), liberar.getMessage());
        BusinessRuleException crecer = assertThrows(BusinessRuleException.class,
                () -> ordenService.cambiarCantidad(orden.id(), pt1, new CantidadProductoRequestDTO(9), USUARIO));
        assertTrue(crecer.getMessage().contains("no alcanzan los componentes: IT-PT1 · LAM/IT en 1A001: faltan 2"),
                crecer.getMessage());
        assertEquals(8, producto(ordenService.obtener(orden.id()), "IT-PT1").cantidad());
        mover("LAM/IT", a1, "2");
        mover("RESINA-IT", r1, "0.5");
        assertEquals(9, producto(ordenService.cambiarCantidad(orden.id(), pt1, new CantidadProductoRequestDTO(9), USUARIO),
                "IT-PT1").cantidad());
        ordenService.cambiarCantidad(orden.id(), pt1, new CantidadProductoRequestDTO(8), USUARIO);
        // Los semiterminados sin componentes no piden material
        despacharTodo(ordenService.solicitarMaterial(orden.id(), USUARIO));

        // 4 piezas avanzan: la línea tiene una pieza aún en Solicitado y va ahí
        entregar(orden.id(), pt1, "SOLICITADO", "EN_ENSAMBLE", 4, null);
        assertEquals("SOLICITADO", codigoEstadoLinea(l1));
        entregar(orden.id(), pt1, "SOLICITADO", "EN_ENSAMBLE", 4, null);
        assertEquals("EN_ENSAMBLE", codigoEstadoLinea(l1));
        assertEquals(BigDecimal.ZERO, saldo("LAM/IT", "PRODUCCION"));

        // Las piezas devueltas al primer proceso no consumen otra vez (la fábrica ya no tiene material)
        entregar(orden.id(), pt1, "EN_ENSAMBLE", "SOLICITADO", 2, "Rebaba");
        assertEquals(8, producto(entregar(orden.id(), pt1, "SOLICITADO", "EN_ENSAMBLE", 2, null), "IT-PT1")
                .piezasConsumidas());

        // Una pieza más: reserva en el almacén y la pide; al anular la orden la solicitud pendiente se anula
        ordenService.cambiarCantidad(orden.id(), pt1, new CantidadProductoRequestDTO(9), USUARIO);
        OrdenProduccionDTO otraPieza = ordenService.solicitarMaterial(orden.id(), USUARIO);
        assertEquals(List.of(new BigDecimal("0.5"), new BigDecimal("2")), otraPieza.solicitudes().stream()
                .filter(s -> s.estado() == EstadoSolicitudMaterial.PENDIENTE)
                .map(s -> s.lineas().getFirst().cantidad()).sorted().toList());

        OrdenProduccionDTO anulada = ordenService.anular(orden.id(), "Se cambió el diseño del producto", USUARIO);
        assertEquals(EstadoOrdenProduccion.ANULADA, anulada.estado());
        assertTrue(anulada.solicitudes().stream().noneMatch(s -> s.estado() == EstadoSolicitudMaterial.PENDIENTE));
        assertEquals(2, anulada.solicitudes().stream().filter(s -> s.estado() == EstadoSolicitudMaterial.ANULADA)
                .count());
        assertThrows(BusinessRuleException.class, () -> entregar(orden.id(), pt1, "EN_ENSAMBLE", "RESINA", 1, null));
        pedidoService.transicionarEstadoDetalle(l1, new CambioEstadoDetalleRequestDTO(estado("RESINA"), 5, null), USUARIO);
        assertEquals("RESINA", codigoEstadoLinea(l1));

        // Solo entran los pedidos en Solicitado: uno recién creado ni aparece en las pendientes ni se puede incluir
        long creado = linea(pedido("IT-P9", "CREADO"), 1, "IT-PT1", 3);
        assertTrue(ordenService.lineasPendientes("IT-P9", PageRequest.of(0, 10)).isEmpty());
        BusinessRuleException noSolicitado = assertThrows(BusinessRuleException.class, () -> ordenService.crear(
                new OrdenProduccionRequestDTO(null, null, List.of(new ProductoOrdenRequestDTO("IT-PT1", 3, null,
                        List.of(new VinculoLineaRequestDTO(creado, 3))))), USUARIO));
        assertTrue(noSolicitado.getMessage().contains("solo entran a producción los pedidos en estado SOLICITADO"),
                noSolicitado.getMessage());

        // Una línea que avanzó por su cuenta ya no entra en una orden
        BusinessRuleException avanzada = assertThrows(BusinessRuleException.class, () -> ordenService.crear(
                new OrdenProduccionRequestDTO(null, null, List.of(new ProductoOrdenRequestDTO("IT-PT1", 5, null,
                        List.of(new VinculoLineaRequestDTO(l1, 5))))), USUARIO));
        assertTrue(avanzada.getMessage().contains("ya avanzó por su cuenta"), avanzada.getMessage());

        // Las rutas solo llevan procesos: la etapa de almacén va sola al final
        assertThrows(BusinessRuleException.class, () -> rutaService.crear(new RutaProduccionRequestDTO("Mala", null,
                List.of(paso("EN_ENSAMBLE", bodega("1F001")), paso("ALMACEN1", bodega("1F001"))), null)));
    }

    @Test
    void losComponentesSeReservanPorOrdenDeLlegadaYTodoONada() {
        mover("LAM/IT", a1, "10");
        mover("RESINA-IT", r1, "10");
        OrdenProduccionDTO a = libre("IT-PT1", 4);   // 8 láminas: alcanzan
        OrdenProduccionDTO b = libre("IT-PT1", 3);   // 6 láminas: quedan 2 libres, no se reserva nada de ellas
        assertEquals(new BigDecimal("8"), lamina(a).reservado());
        assertEquals(BigDecimal.ZERO, lamina(b).reservado());
        assertFalse(lamina(b).reservadoCompleto());
        assertFalse(lamina(b).alcanza());
        assertTrue(producto(b, "IT-PT1").componentes().get(1).reservadoCompleto(), "La resina sí alcanzó");

        // Sin ruta no sabe a qué fábrica pedir ni puede iniciar
        BusinessRuleException sinRuta = assertThrows(BusinessRuleException.class,
                () -> ordenService.solicitarMaterial(a.id(), USUARIO));
        assertTrue(sinRuta.getMessage().contains("Asigne la fábrica del primer paso en la ruta de producción de: "
                + "IT-PT1 (sin ruta)"), sinRuta.getMessage());
        assertThrows(BusinessRuleException.class, () -> ordenService.iniciarProduccion(a.id(), USUARIO));

        // Lo reservado por las órdenes no sale con un movimiento manual
        BusinessRuleException comprometidas = assertThrows(BusinessRuleException.class, () -> inventarioService.registrar(
                new MovimientoRequestDTO(TipoMovimientoInventario.SALIDA, "LAM/IT", a1, null, new BigDecimal("3"), null,
                        null), USUARIO));
        assertTrue(comprometidas.getMessage().contains("comprometidas para pedidos u órdenes en 1A001: solo se pueden sacar 2"),
                comprometidas.getMessage());

        // Llegan 4 más: la orden nueva no adelanta a B, que esperaba primero
        mover("LAM/IT", a1, "4");
        OrdenProduccionDTO c = libre("IT-PT1", 2);
        assertEquals(new BigDecimal("6"), lamina(ordenService.obtener(b.id())).reservado());
        assertEquals(BigDecimal.ZERO, lamina(c).reservado());

        // A libera sus láminas y C las toma sin esperar su turno
        ordenService.liberarComponentes(a.id(), USUARIO);
        assertEquals(BigDecimal.ZERO, lamina(ordenService.obtener(a.id())).reservado());
        assertEquals(new BigDecimal("4"), lamina(ordenService.reservarComponentes(c.id(), USUARIO)).reservado());

        // Asignar pendientes: A recupera su resina, pero pide 8 láminas y quedan 4 libres; nada se reserva a medias
        AsignacionReservasDTO asignacion = ordenService.asignarReservasPendientes(USUARIO);
        assertEquals(1, asignacion.componentesReservados());
        assertEquals(1, asignacion.componentesPendientes());
        assertEquals(List.of(a.numero()), asignacion.ordenesPendientes());
        assertTrue(asignacion.detallePendientes().getFirst().contains("LAM/IT en 1A001: faltan 8, hay 4 libres"),
                asignacion.detallePendientes().toString());
        assertEquals(BigDecimal.ZERO, lamina(ordenService.obtener(a.id())).reservado());

        // Bajar la cantidad libera lo que sobra; anular libera todo
        OrdenProduccionDTO menos = ordenService.cambiarCantidad(c.id(), producto(c, "IT-PT1").id(),
                new CantidadProductoRequestDTO(1), USUARIO);
        assertEquals(new BigDecimal("2"), lamina(menos).reservado());
        assertEquals(1, reservaService.listar(c.numero(), PageRequest.of(0, 10)).getContent().stream()
                .filter(r -> "LAM/IT".equals(r.itemCodigo())).count());
        ordenService.anular(b.id(), "Cancelada", USUARIO);
        assertEquals(0, jdbc.queryForObject("""
                SELECT COUNT(*) FROM Reserva_Inventario r JOIN Orden_Produccion_Producto p
                  ON p.id = r.orden_produccion_producto_id WHERE p.orden_produccion_id = ?""", Integer.class, b.id()));

        // El listado filtra por uno o varios estados (las abiertas son las programadas y las en producción)
        assertEquals(2, ordenService.listar("", List.of(EstadoOrdenProduccion.PROGRAMADA,
                EstadoOrdenProduccion.EN_PRODUCCION), null, PageRequest.of(0, 10)).getTotalElements());
        assertEquals(List.of(b.numero()), ordenService.listar("", List.of(EstadoOrdenProduccion.ANULADA), null,
                PageRequest.of(0, 10)).getContent().stream().map(OrdenProduccionResumenDTO::numero).toList());
        assertEquals(3, ordenService.listar("", null, null, PageRequest.of(0, 10)).getTotalElements());

        // Ahora A sí alcanza: 14 - 2 de C = 12 libres
        assertEquals(1, ordenService.asignarReservasPendientes(USUARIO).componentesReservados());
        assertEquals(new BigDecimal("8"), lamina(ordenService.obtener(a.id())).reservado());
    }

    private OrdenProduccionDTO libre(String item, int cantidad) {
        return ordenService.crear(new OrdenProduccionRequestDTO(null, null,
                List.of(new ProductoOrdenRequestDTO(item, cantidad, null, null))), USUARIO);
    }

    private static ComponenteOrdenDTO lamina(OrdenProduccionDTO orden) {
        return producto(orden, "IT-PT1").componentes().stream().filter(c -> c.codigo().equals("LAM/IT")).findFirst()
                .orElseThrow();
    }

    /** La fábrica 1F001 hace todos los procesos. */
    private int fabrica() {
        int f1 = bodega("1F001");
        fabricaService.asignarProcesos(f1, new ProcesosFabricaRequestDTO(
                List.of(estado("SOLICITADO"), estado("EN_ENSAMBLE"), estado("RESINA"), estado("CALIDAD"))));
        return f1;
    }

    /** IT-PT1 recorre todos los procesos en la fábrica. */
    private void rutaCompleta(int fabrica) {
        rutaService.asignar(rutaService.crear(new RutaProduccionRequestDTO("Completa", null,
                List.of(paso("SOLICITADO", fabrica), paso("EN_ENSAMBLE", fabrica), paso("RESINA", fabrica),
                        paso("CALIDAD", fabrica)), null)).id(), new AsignacionItemsRequestDTO(List.of("IT-PT1")));
    }

    private void despacharTodo(OrdenProduccionDTO orden) {
        orden.solicitudes().stream()
                .filter(s -> s.estado() == EstadoSolicitudMaterial.PENDIENTE)
                .forEach(s -> solicitudService.despachar(s.id(), null, USUARIO));
    }

    private PasoRutaRequestDTO paso(String etapa, int fabrica) {
        return new PasoRutaRequestDTO(estado(etapa), fabrica, null);
    }

    private OrdenProduccionDTO entregar(long ordenId, long productoId, String origen, String destino, int cantidad,
                                        String observaciones) {
        return entregaService.entregar(ordenId, new EntregaProcesoRequestDTO(productoId, estado(origen), estado(destino),
                cantidad, observaciones), USUARIO);
    }

    private static ProductoOrdenDTO producto(OrdenProduccionDTO orden, String item) {
        return orden.productos().stream().filter(p -> p.itemCodigo().equals(item)).findFirst().orElseThrow();
    }

    private static Map<String, Integer> piezas(ProductoOrdenDTO producto) {
        return producto.etapas().stream().collect(Collectors.toMap(e -> e.etapa().codigo(), EtapaProductoDTO::cantidad));
    }

    private void mover(String item, int slot, String cantidad) {
        inventarioService.registrar(new MovimientoRequestDTO(TipoMovimientoInventario.ENTRADA, item, null, slot,
                new BigDecimal(cantidad), null, null), USUARIO);
    }

    private BigDecimal saldo(String item, String slot) {
        return inventarioService.existencias(item, null, PageRequest.of(0, 50)).getContent().stream()
                .filter(e -> e.slotCodigo().equals(slot) && e.itemCodigo().equals(item))
                .map(ExistenciaDTO::cantidad).findFirst().orElse(BigDecimal.ZERO);
    }

    /** Pedido en Solicitado: el estado que entra a producción. */
    private long pedido(String numero) {
        return pedido(numero, "SOLICITADO");
    }

    private long pedido(String numero, String estado) {
        jdbc.update("""
                INSERT INTO Pedido (filemaker_id, numero_pedido, cliente_id, estado_actual_id, fecha_creacion_fm)
                SELECT ?, ?, c.id, e.id, SYSUTCDATETIME() FROM Cliente c, Estado_Pedido e
                WHERE c.filemaker_id = 'IT Cliente' AND e.codigo = ?""", numero, numero, estado);
        return jdbc.queryForObject("SELECT id FROM Pedido WHERE filemaker_id = ?", Long.class, numero);
    }

    private long linea(long pedidoId, int posicion, String producto, int cantidad) {
        String filemakerId = pedidoId + "-" + posicion;
        jdbc.update("""
                INSERT INTO Pedido_Detalle (filemaker_id, posicion, pedido_id, producto_id, estado_actual_id,
                                            cantidad_solicitada, precio_unitario)
                SELECT ?, ?, ?, p.id, e.id, ?, 0 FROM Producto p, Estado_Detalle e
                WHERE p.filemaker_id = ? AND e.codigo = 'CREADO'""", filemakerId, posicion, pedidoId, cantidad, producto);
        return jdbc.queryForObject("SELECT id FROM Pedido_Detalle WHERE filemaker_id = ?", Long.class, filemakerId);
    }

    private String codigoEstadoLinea(long detalleId) {
        return jdbc.queryForObject("""
                SELECT e.codigo FROM Pedido_Detalle d JOIN Estado_Detalle e ON e.id = d.estado_actual_id
                WHERE d.id = ?""", String.class, detalleId);
    }

    private int estado(String codigo) {
        return jdbc.queryForObject("SELECT id FROM Estado_Detalle WHERE codigo = ?", Integer.class, codigo);
    }

    private int bodega(String codigo) {
        return jdbc.queryForObject("SELECT id FROM Bodega WHERE codigo = ?", Integer.class, codigo);
    }

    /** Usuario con un rol y las bodegas que atiende. */
    private void usuario(String email, String rol, String... bodegas) {
        jdbc.update("INSERT INTO Usuario (email, password_hash, activo) VALUES (?, 'x', 1)", email);
        jdbc.update("""
                INSERT INTO Usuario_Rol (usuario_id, rol_id)
                SELECT u.id, r.id FROM Usuario u CROSS JOIN Rol r WHERE u.email = ? AND r.codigo = ?""", email, rol);
        for (String bodega : bodegas) {
            jdbc.update("""
                    INSERT INTO Usuario_Bodega (usuario_id, bodega_id)
                    SELECT u.id, b.id FROM Usuario u CROSS JOIN Bodega b WHERE u.email = ? AND b.codigo = ?""",
                    email, bodega);
        }
    }

    /** Números de la bandeja del usuario, de la más antigua. */
    private List<String> numeros(String usuario) {
        return solicitudService.listar("", null, null, null, PageRequest.of(0, 10), usuario).getContent().stream()
                .map(SolicitudMaterialDTO::numero).toList();
    }

}
