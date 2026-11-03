package co.com.plast_innova.app_plastinnova_backend.modules.production.infrastructure.controllers;

import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.FabricaDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.ProcesosFabricaRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.TipoBodegaRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.services.FabricaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/fabricas")
@RequiredArgsConstructor
@Tag(name = "Fábricas", description = "Tipo de cada bodega (almacén, fábrica, producto terminado) y procesos de las fábricas.")
public class FabricaController {

    private final FabricaService fabricaService;

    @Operation(summary = "Bodegas y procesos", description = "Todas las bodegas por código; las fábricas con sus procesos.")
    @GetMapping
    @PreAuthorize("hasAuthority('produccion:ver')")
    public List<FabricaDTO> listar() {
        return fabricaService.listar();
    }

    @Operation(summary = "Cambiar el tipo de una bodega",
            description = "Una fábrica que hace pasos de alguna ruta no puede dejar de serlo.")
    @PutMapping("/{id}/tipo")
    @PreAuthorize("hasAuthority('inventario:gestionar')")
    public FabricaDTO cambiarTipo(@PathVariable Integer id, @Valid @RequestBody TipoBodegaRequestDTO request) {
        return fabricaService.cambiarTipo(id, request);
    }

    @Operation(summary = "Procesos de una fábrica",
            description = "Reemplaza sus procesos. No se quita uno que la fábrica hace en alguna ruta.")
    @PutMapping("/{id}/procesos")
    @PreAuthorize("hasAuthority('produccion:gestionar')")
    public FabricaDTO asignarProcesos(@PathVariable Integer id, @Valid @RequestBody ProcesosFabricaRequestDTO request) {
        return fabricaService.asignarProcesos(id, request);
    }
}
