package co.com.plast_innova.app_plastinnova_backend.modules.production.application.services;

import co.com.plast_innova.app_plastinnova_backend.modules.catalog.domain.EstadoDetalle;
import co.com.plast_innova.app_plastinnova_backend.modules.material.domain.Bodega;
import co.com.plast_innova.app_plastinnova_backend.modules.material.domain.TipoBodega;
import co.com.plast_innova.app_plastinnova_backend.modules.material.repositories.BodegaRepository;
import co.com.plast_innova.app_plastinnova_backend.modules.order.application.mapper.PedidoMapper;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.FabricaDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.ProcesosFabricaRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto.TipoBodegaRequestDTO;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.FabricaProceso;
import co.com.plast_innova.app_plastinnova_backend.modules.production.repositories.FabricaProcesoRepository;
import co.com.plast_innova.app_plastinnova_backend.shared.exception.BusinessRuleException;
import co.com.plast_innova.app_plastinnova_backend.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Tipo de las bodegas y procesos que hace cada fábrica. Los pasos de las rutas solo los hacen fábricas con ese proceso,
 * así que no se le quita un proceso a una fábrica (ni deja de ser fábrica) mientras una ruta lo use.
 */
@Service
@RequiredArgsConstructor
public class FabricaService {

    private final BodegaRepository bodegaRepository;
    private final FabricaProcesoRepository fabricaProcesoRepository;
    private final RutaProduccionService rutas;
    private final PedidoMapper pedidoMapper;

    /** Todas las bodegas con su tipo; las fábricas con sus procesos. */
    @Transactional(readOnly = true)
    public List<FabricaDTO> listar() {
        Map<Integer, List<EstadoDetalle>> procesos = new LinkedHashMap<>();
        fabricaProcesoRepository.findAllByOrderByEtapaOrdenLogicoAsc()
                .forEach(fp -> procesos.computeIfAbsent(fp.getFabrica().getId(), k -> new ArrayList<>()).add(fp.getEtapa()));
        return bodegaRepository.findAllByOrderByCodigoAsc().stream()
                .map(b -> dto(b, procesos.getOrDefault(b.getId(), List.of())))
                .toList();
    }

    @Transactional
    public FabricaDTO cambiarTipo(Integer bodegaId, TipoBodegaRequestDTO request) {
        Bodega bodega = bodega(bodegaId);
        if (bodega.getTipo() == request.tipo()) {
            return dto(bodega);
        }
        if (bodega.getTipo() == TipoBodega.FABRICA) {
            List<String> enRutas = fabricaProcesoRepository.rutasDeFabrica(bodegaId);
            if (!enRutas.isEmpty()) {
                throw new BusinessRuleException(bodega.getCodigo() + " hace pasos de las rutas " + String.join(", ", enRutas)
                        + ": cámbielos a otra fábrica primero.");
            }
            fabricaProcesoRepository.deleteAll(fabricaProcesoRepository.findByFabricaId(bodegaId));
        }
        bodega.setTipo(request.tipo());
        bodegaRepository.save(bodega);
        return dto(bodega);
    }

    @Transactional
    public FabricaDTO asignarProcesos(Integer bodegaId, ProcesosFabricaRequestDTO request) {
        Bodega fabrica = bodega(bodegaId);
        if (fabrica.getTipo() != TipoBodega.FABRICA) {
            throw new BusinessRuleException(fabrica.getCodigo() + " no es una fábrica: cambie su tipo primero.");
        }
        Map<Integer, EstadoDetalle> validos = rutas.procesos().stream()
                .collect(Collectors.toMap(EstadoDetalle::getId, Function.identity()));
        List<FabricaProceso> actuales = fabricaProcesoRepository.findByFabricaId(bodegaId);
        Map<Integer, EstadoDetalle> tenia = actuales.stream()
                .collect(Collectors.toMap(fp -> fp.getEtapa().getId(), FabricaProceso::getEtapa));
        Set<Integer> pedidos = new HashSet<>(request.etapaIds());
        for (Integer etapaId : pedidos) {
            // Una etapa que ya tenía y dejó de ser proceso (p. ej. se desactivó) se conserva; solo se validan las nuevas
            if (!tenia.containsKey(etapaId) && !validos.containsKey(etapaId)) {
                throw new BusinessRuleException("La etapa " + etapaId + " no es un proceso: debe estar activa y no ser "
                        + "la inicial, una final ni la de almacén.");
            }
        }
        for (FabricaProceso fp : actuales) {
            if (!pedidos.contains(fp.getEtapa().getId())) {
                List<String> enRutas = fabricaProcesoRepository.rutasConPaso(bodegaId, fp.getEtapa().getId());
                if (!enRutas.isEmpty()) {
                    throw new BusinessRuleException(fabrica.getCodigo() + " hace " + fp.getEtapa().getNombre()
                            + " en las rutas " + String.join(", ", enRutas) + ": cambie esos pasos a otra fábrica primero.");
                }
                fabricaProcesoRepository.delete(fp);
            }
        }
        pedidos.stream().filter(id -> !tenia.containsKey(id))
                .forEach(id -> fabricaProcesoRepository.save(new FabricaProceso(fabrica, validos.get(id))));
        return dto(fabrica, pedidos.stream().map(id -> tenia.containsKey(id) ? tenia.get(id) : validos.get(id)).toList());
    }

    private FabricaDTO dto(Bodega bodega) {
        return dto(bodega, fabricaProcesoRepository.findByFabricaId(bodega.getId()).stream()
                .map(FabricaProceso::getEtapa).toList());
    }

    private FabricaDTO dto(Bodega bodega, List<EstadoDetalle> procesos) {
        return new FabricaDTO(bodega.getId(), bodega.getCodigo(), bodega.getDescripcion(), bodega.getTipo(),
                procesos.stream()
                        .sorted(Comparator.comparing(EstadoDetalle::getOrdenLogico).thenComparing(EstadoDetalle::getId))
                        .map(pedidoMapper::toEstadoResponseDTO)
                        .toList());
    }

    private Bodega bodega(Integer id) {
        return bodegaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("La bodega " + id + " no existe."));
    }
}
