package co.com.plast_innova.app_plastinnova_backend.modules.production.infrastructure.controllers;

import co.com.plast_innova.app_plastinnova_backend.modules.order.application.dto.JustificacionRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.DespachoSolicitudRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.SolicitudMaterialDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.services.SolicitudMaterialService;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.EstadoSolicitudMaterial;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/solicitudes-material")
@RequiredArgsConstructor
@Tag(name = "Solicitudes de material",
        description = "Lo que las órdenes de producción piden a los almacenes para las fábricas: bandeja del almacén "
                + "(despachar) y de la fábrica (confirmar recepción).")
public class SolicitudMaterialController {

    private static final int TAMANO_MAXIMO_PAGINA = 100;
    private static final String VER = "hasAnyAuthority('produccion:ver', 'solicitud:despachar', 'solicitud:recibir')";

    private final SolicitudMaterialService solicitudService;

    @Operation(summary = "Solicitudes de material",
            description = "De la más antigua. El estado se puede repetir; el texto filtra por número de solicitud, de "
                    + "orden o código de componente; origenId por almacén que despacha y fabricaId por fábrica que "
                    + "recibe. Quien tiene bodegas asignadas ve solo las que salen de ellas o llegan a ellas; un almacenista "
                    + "sin bodegas, ninguna.")
    @GetMapping
    @PreAuthorize(VER)
    public PagedModel<SolicitudMaterialDTO> listar(@RequestParam(defaultValue = "") String texto,
                                                   @RequestParam(required = false) List<EstadoSolicitudMaterial> estado,
                                                   @RequestParam(required = false) Integer origenId,
                                                   @RequestParam(required = false) Integer fabricaId,
                                                   @RequestParam(defaultValue = "0") int pagina,
                                                   @RequestParam(defaultValue = "25") int tamano,
                                                   @Parameter(hidden = true) Principal principal) {
        PageRequest pageable = PageRequest.of(Math.max(pagina, 0), Math.clamp(tamano, 1, TAMANO_MAXIMO_PAGINA));
        return new PagedModel<>(solicitudService.listar(texto, estado, origenId, fabricaId, pageable,
                principal.getName()));
    }

    @Operation(summary = "Detalle de la solicitud",
            description = "Pendiente: con los saldos de cada componente en los slots del almacén que despacha.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "La solicitud"),
            @ApiResponse(responseCode = "404", description = "La solicitud no existe o no es de sus bodegas",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/{id}")
    @PreAuthorize(VER)
    public SolicitudMaterialDTO obtener(@PathVariable Long id, @Parameter(hidden = true) Principal principal) {
        return solicitudService.obtener(id, principal.getName());
    }

    @Operation(summary = "Despachar la solicitud",
            description = "Completa: cada componente se traslada del almacén al slot de recepción de la fábrica y la "
                    + "reserva de la orden pasa a la fábrica. Opcional: el slot de donde sale primero cada línea.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Solicitud despachada"),
            @ApiResponse(responseCode = "403", description = "El almacén de origen no es de sus bodegas",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "No está pendiente, la orden se cerró o no alcanzan las "
                    + "existencias del almacén",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/{id}/despacho")
    @PreAuthorize("hasAuthority('solicitud:despachar')")
    public SolicitudMaterialDTO despachar(@PathVariable Long id,
                                          @Valid @RequestBody(required = false) DespachoSolicitudRequestDTO request,
                                          @Parameter(hidden = true) Principal principal) {
        return solicitudService.despachar(id, request, principal.getName());
    }

    @Operation(summary = "Confirmar recepción", description = "La fábrica confirma que le llegó lo despachado. Con "
            + "bodegas asignadas, solo en sus fábricas (403).")
    @PostMapping("/{id}/recepcion")
    @PreAuthorize("hasAuthority('solicitud:recibir')")
    public SolicitudMaterialDTO recibir(@PathVariable Long id, @Parameter(hidden = true) Principal principal) {
        return solicitudService.recibir(id, principal.getName());
    }

    @Operation(summary = "Anular la solicitud", description = "Solo pendiente.")
    @PostMapping("/{id}/anulacion")
    @PreAuthorize("hasAuthority('produccion:gestionar')")
    public SolicitudMaterialDTO anular(@PathVariable Long id, @Valid @RequestBody JustificacionRequestDTO request,
                                       @Parameter(hidden = true) Principal principal) {
        return solicitudService.anular(id, request.justificacion(), principal.getName());
    }
}
