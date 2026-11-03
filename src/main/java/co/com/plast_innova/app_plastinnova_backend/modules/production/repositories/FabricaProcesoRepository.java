package co.com.plast_innova.app_plastinnova_backend.modules.production.repositories;

import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.FabricaProceso;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FabricaProcesoRepository extends JpaRepository<FabricaProceso, FabricaProceso.Clave> {

    @EntityGraph(attributePaths = "etapa")
    List<FabricaProceso> findAllByOrderByEtapaOrdenLogicoAsc();

    @EntityGraph(attributePaths = "etapa")
    List<FabricaProceso> findByFabricaId(Integer fabricaId);

    boolean existsByFabricaIdAndEtapaId(Integer fabricaId, Integer etapaId);

    /** Rutas que tienen un paso de la etapa hecho por la fábrica (nacional o internacional). */
    @Query("""
        SELECT DISTINCT p.ruta.nombre FROM RutaProduccionEtapa p
        WHERE p.etapa.id = :etapaId AND (p.fabrica.id = :fabricaId OR p.fabricaInternacional.id = :fabricaId)
        ORDER BY p.ruta.nombre""")
    List<String> rutasConPaso(@Param("fabricaId") Integer fabricaId, @Param("etapaId") Integer etapaId);

    /** Rutas con algún paso hecho por la fábrica. */
    @Query("""
        SELECT DISTINCT p.ruta.nombre FROM RutaProduccionEtapa p
        WHERE p.fabrica.id = :fabricaId OR p.fabricaInternacional.id = :fabricaId
        ORDER BY p.ruta.nombre""")
    List<String> rutasDeFabrica(@Param("fabricaId") Integer fabricaId);
}
