package co.com.plast_innova.app_plastinnova_backend.modules.production.repositories;

import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.EstadoSolicitudMaterial;
import co.com.plast_innova.app_plastinnova_backend.modules.production.domain.SolicitudMaterial;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface SolicitudMaterialRepository extends JpaRepository<SolicitudMaterial, Long> {

    @Query(value = "SELECT NEXT VALUE FOR Seq_Solicitud_Material", nativeQuery = true)
    long siguienteNumero();

    /** Un despacho, una recepción o una anulación a la vez por solicitud. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SolicitudMaterial s WHERE s.id = :id")
    Optional<SolicitudMaterial> bloquear(@Param("id") Long id);

    @EntityGraph(attributePaths = {"orden", "bodegaOrigen", "fabrica", "lineas", "lineas.item", "lineas.producto",
            "lineas.producto.item"})
    Optional<SolicitudMaterial> findDetalleById(Long id);

    @EntityGraph(attributePaths = {"bodegaOrigen", "fabrica", "lineas", "lineas.item", "lineas.producto",
            "lineas.producto.item"})
    List<SolicitudMaterial> findByOrdenIdOrderByIdDesc(Long ordenId);

    List<SolicitudMaterial> findByOrdenIdAndEstado(Long ordenId, EstadoSolicitudMaterial estado);

    boolean existsByLineasProductoId(Long productoId);

    /** Lo que las solicitudes pendientes ya piden del componente para el producto desde ese almacén. */
    @Query("""
            SELECT COALESCE(SUM(l.cantidad), 0) FROM SolicitudMaterialLinea l
            WHERE l.producto.id = :productoId AND l.item.id = :itemId AND l.solicitud.bodegaOrigen.id = :origenId
              AND l.solicitud.estado = co.com.plast_innova.app_plastinnova_backend.modules.production.domain.EstadoSolicitudMaterial.PENDIENTE""")
    BigDecimal pendientePorDespachar(@Param("productoId") Long productoId, @Param("itemId") Integer itemId,
                                     @Param("origenId") Integer origenId);

    /**
     * De la más antigua a la más reciente (la fila del almacén). El texto filtra por número de solicitud, de orden o
     * código de un componente; las bodegas, por almacén de origen o fábrica de destino. Sin todasBodegas, solo las que salen
     * de alguna de las bodegas o llegan a ella (no vacía).
     */
    @Query(value = """
            SELECT s FROM SolicitudMaterial s
            WHERE (:todos = true OR s.estado IN :estados)
              AND (:origenId IS NULL OR s.bodegaOrigen.id = :origenId)
              AND (:fabricaId IS NULL OR s.fabrica.id = :fabricaId)
              AND (:todasBodegas = true OR s.bodegaOrigen.id IN :bodegas OR s.fabrica.id IN :bodegas)
              AND (:texto = '' OR s.numero LIKE CONCAT('%', :texto, '%') OR s.orden.numero LIKE CONCAT('%', :texto, '%')
                   OR EXISTS (SELECT 1 FROM SolicitudMaterialLinea l WHERE l.solicitud = s
                              AND l.item.codigo LIKE CONCAT('%', :texto, '%')))
            ORDER BY s.fechaCreacion ASC, s.id ASC""",
            countQuery = """
            SELECT COUNT(s) FROM SolicitudMaterial s
            WHERE (:todos = true OR s.estado IN :estados)
              AND (:origenId IS NULL OR s.bodegaOrigen.id = :origenId)
              AND (:fabricaId IS NULL OR s.fabrica.id = :fabricaId)
              AND (:todasBodegas = true OR s.bodegaOrigen.id IN :bodegas OR s.fabrica.id IN :bodegas)
              AND (:texto = '' OR s.numero LIKE CONCAT('%', :texto, '%') OR s.orden.numero LIKE CONCAT('%', :texto, '%')
                   OR EXISTS (SELECT 1 FROM SolicitudMaterialLinea l WHERE l.solicitud = s
                              AND l.item.codigo LIKE CONCAT('%', :texto, '%')))""")
    Page<SolicitudMaterial> buscar(@Param("texto") String texto, @Param("todos") boolean todos,
                                   @Param("estados") Collection<EstadoSolicitudMaterial> estados,
                                   @Param("origenId") Integer origenId, @Param("fabricaId") Integer fabricaId,
                                   @Param("todasBodegas") boolean todasBodegas,
                                   @Param("bodegas") Collection<Integer> bodegas, Pageable pageable);
}
