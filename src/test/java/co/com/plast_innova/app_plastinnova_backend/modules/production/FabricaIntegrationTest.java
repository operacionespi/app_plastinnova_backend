package co.com.plast_innova.app_plastinnova_backend.modules.production;

import co.com.plast_innova.app_plastinnova_backend.modules.material.application.services.CargaListaMaterialesService;
import co.com.plast_innova.app_plastinnova_backend.modules.material.domain.TipoBodega;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.FabricaDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.PasoRutaDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.PasoRutaRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.ProcesosFabricaRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.RutaProduccionDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.RutaProduccionRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.TipoBodegaRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.services.FabricaService;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.services.RutaProduccionService;
import co.com.plast_innova.app_plastinnova_backend.shared.exception.BusinessRuleException;
import co.com.plast_innova.app_plastinnova_backend.support.PruebaIntegracion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tipo de las bodegas, procesos de las fábricas y fábrica de cada paso de las rutas (V20). */
@SpringBootTest
class FabricaIntegrationTest extends PruebaIntegracion {

    private static final String BODEGAS = """
            f150_id,f150_descripcion,f150_descripcion_corta
            1A001,Almacen semiterminado,Almacen1
            1F001,Fabrica uno,Fabrica1
            1P001,Alistamiento internacional,AlistInt
            1P002,Alistamiento nacional,AlistNal
            1P004,Despacho nacional,DespNal
            1I001,Area de mantenimiento,Mantenim
            """;
    private static final String ITEMS = """
            f120_id,f120_referencia,f120_descripcion,f120_id_tipo_inv_serv,f120_id_unidad_inventario
            1,IT-PT1,Lámpara IT,ProductoTerminado,Und
            """;
    private static final String LISTA = """
            Secuencia,Item_Padre,Item_Hijo,Cantidad_Hijo,Id_Operacion,Bodega
            """;
    private static final String USUARIO = "admin@plast-innova.com.co";

    @Autowired private CargaListaMaterialesService cargaListaService;
    @Autowired private FabricaService fabricaService;
    @Autowired private RutaProduccionService rutaService;
    @Autowired private JdbcTemplate jdbc;

    @BeforeEach
    void preparar() {
        limpiar();
        cargaListaService.cargar(BODEGAS.getBytes(StandardCharsets.UTF_8), ITEMS.getBytes(StandardCharsets.UTF_8),
                LISTA.getBytes(StandardCharsets.UTF_8), USUARIO);
    }

    @AfterEach
    void limpiar() {
        for (String tabla : List.of("Item_Ruta", "Ruta_Produccion_Etapa", "Ruta_Produccion", "Fabrica_Proceso",
                "Lista_Material", "Item", "Bodega", "Carga_Lista_Materiales")) {
            jdbc.update("DELETE FROM " + tabla);
        }
    }

    @Test
    void laCargaTipificaLasBodegasYElTipoSeConservaAlRecargar() {
        Map<String, TipoBodega> tipos = tipos();
        assertEquals(TipoBodega.ALMACEN, tipos.get("1A001"));
        assertEquals(TipoBodega.FABRICA, tipos.get("1F001"));
        assertEquals(TipoBodega.FABRICA, tipos.get("1P002"));
        assertEquals(TipoBodega.PRODUCTO_TERMINADO, tipos.get("1P004"));
        assertEquals(TipoBodega.OTRO, tipos.get("1I001"), "Las áreas internas son indirectas");

        fabricaService.cambiarTipo(bodega("1P001"), new TipoBodegaRequestDTO(TipoBodega.ALMACEN));
        cargaListaService.cargar(BODEGAS.getBytes(StandardCharsets.UTF_8), ITEMS.getBytes(StandardCharsets.UTF_8),
                LISTA.getBytes(StandardCharsets.UTF_8), USUARIO);
        assertEquals(TipoBodega.ALMACEN, tipos().get("1P001"), "La carga no sobrescribe el tipo elegido en la app");
    }

    @Test
    void lasRutasSoloUsanFabricasConElProceso() {
        int f1 = bodega("1F001");
        int nacional = bodega("1P002");
        int internacional = bodega("1P001");
        // Solo las fábricas tienen procesos, y solo procesos del catálogo (no la etapa de almacén)
        assertThrows(BusinessRuleException.class, () -> fabricaService.asignarProcesos(bodega("1A001"),
                new ProcesosFabricaRequestDTO(List.of(estado("EN_ENSAMBLE")))));
        assertThrows(BusinessRuleException.class, () -> fabricaService.asignarProcesos(f1,
                new ProcesosFabricaRequestDTO(List.of(estado("ALMACEN1")))));

        FabricaDTO fabrica = fabricaService.asignarProcesos(f1,
                new ProcesosFabricaRequestDTO(List.of(estado("CALIDAD"), estado("EN_ENSAMBLE"))));
        assertEquals(List.of("EN_ENSAMBLE", "CALIDAD"), fabrica.procesos().stream().map(e -> e.codigo()).toList());
        fabricaService.asignarProcesos(nacional, new ProcesosFabricaRequestDTO(List.of(estado("RESINA"))));
        fabricaService.asignarProcesos(internacional, new ProcesosFabricaRequestDTO(List.of(estado("RESINA"))));

        // La fábrica tiene que hacer el proceso del paso
        BusinessRuleException sinProceso = assertThrows(BusinessRuleException.class, () -> rutaService.crear(
                ruta("Mala", new PasoRutaRequestDTO(estado("RESINA"), f1, null))));
        assertTrue(sinProceso.getMessage().contains("no hace"), sinProceso.getMessage());
        assertThrows(BusinessRuleException.class, () -> rutaService.crear(
                ruta("Mala", new PasoRutaRequestDTO(estado("EN_ENSAMBLE"), bodega("1A001"), null))));

        RutaProduccionDTO ruta = rutaService.crear(ruta("Lámparas",
                new PasoRutaRequestDTO(estado("EN_ENSAMBLE"), f1, f1),
                new PasoRutaRequestDTO(estado("RESINA"), nacional, internacional)));
        PasoRutaDTO ensamble = ruta.pasos().getFirst();
        assertEquals("1F001", ensamble.fabrica().codigo());
        assertNull(ensamble.fabricaInternacional(), "La misma fábrica para internacionales se guarda vacía");
        assertEquals("1P001", ruta.pasos().get(1).fabricaInternacional().codigo());

        // No se le quita a una fábrica un proceso que hace en una ruta, ni deja de ser fábrica
        BusinessRuleException enUso = assertThrows(BusinessRuleException.class, () -> fabricaService.asignarProcesos(
                internacional, new ProcesosFabricaRequestDTO(List.of())));
        assertTrue(enUso.getMessage().contains("Lámparas"), enUso.getMessage());
        assertThrows(BusinessRuleException.class, () -> fabricaService.cambiarTipo(f1,
                new TipoBodegaRequestDTO(TipoBodega.ALMACEN)));
        // Sí se quita uno que no usa ninguna ruta
        assertEquals(List.of("EN_ENSAMBLE"), fabricaService.asignarProcesos(f1,
                new ProcesosFabricaRequestDTO(List.of(estado("EN_ENSAMBLE")))).procesos().stream()
                .map(e -> e.codigo()).toList());

        // Un proceso que se desactiva en el catálogo se conserva al guardar los procesos de la fábrica
        List<Integer> conCalidad = List.of(estado("EN_ENSAMBLE"), estado("CALIDAD"));
        fabricaService.asignarProcesos(f1, new ProcesosFabricaRequestDTO(conCalidad));
        jdbc.update("UPDATE Estado_Detalle SET activo = 0 WHERE codigo = 'CALIDAD'");
        try {
            assertEquals(List.of("EN_ENSAMBLE", "CALIDAD"), fabricaService.asignarProcesos(f1,
                    new ProcesosFabricaRequestDTO(conCalidad)).procesos().stream().map(e -> e.codigo()).toList());
            fabricaService.asignarProcesos(f1, new ProcesosFabricaRequestDTO(List.of(estado("EN_ENSAMBLE"))));
        } finally {
            jdbc.update("UPDATE Estado_Detalle SET activo = 1 WHERE codigo = 'CALIDAD'");
        }

        // Una fábrica sin pasos en rutas deja de serlo y pierde sus procesos
        int otra = bodega("1P004");
        fabricaService.cambiarTipo(otra, new TipoBodegaRequestDTO(TipoBodega.FABRICA));
        fabricaService.asignarProcesos(otra, new ProcesosFabricaRequestDTO(List.of(estado("CALIDAD"))));
        FabricaDTO pt = fabricaService.cambiarTipo(otra, new TipoBodegaRequestDTO(TipoBodega.PRODUCTO_TERMINADO));
        assertTrue(pt.procesos().isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM Fabrica_Proceso WHERE bodega_id = ?", Integer.class, otra));
    }

    private static RutaProduccionRequestDTO ruta(String nombre, PasoRutaRequestDTO... pasos) {
        return new RutaProduccionRequestDTO(nombre, null, List.of(pasos), null);
    }

    private Map<String, TipoBodega> tipos() {
        return fabricaService.listar().stream().collect(Collectors.toMap(FabricaDTO::codigo, FabricaDTO::tipo));
    }

    private int estado(String codigo) {
        return jdbc.queryForObject("SELECT id FROM Estado_Detalle WHERE codigo = ?", Integer.class, codigo);
    }

    private int bodega(String codigo) {
        return jdbc.queryForObject("SELECT id FROM Bodega WHERE codigo = ?", Integer.class, codigo);
    }
}
