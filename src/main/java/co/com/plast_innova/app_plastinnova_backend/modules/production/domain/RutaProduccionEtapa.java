package co.com.plast_innova.app_plastinnova_backend.modules.production.domain;

import co.com.plast_innova.app_plastinnova_backend.modules.catalog.domain.EstadoDetalle;
import co.com.plast_innova.app_plastinnova_backend.modules.material.domain.Bodega;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "Ruta_Produccion_Etapa")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class RutaProduccionEtapa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ruta_id", nullable = false)
    private RutaProduccion ruta;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "etapa_id", nullable = false)
    private EstadoDetalle etapa;

    @Column(name = "secuencia", nullable = false)
    private Integer secuencia;

    /** Fábrica que hace el paso (null en las rutas anteriores a V20, hasta que se editen). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fabrica_id")
    private Bodega fabrica;

    /** Fábrica que lo hace para los pedidos internacionales (null: la misma). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fabrica_internacional_id")
    private Bodega fabricaInternacional;
}
