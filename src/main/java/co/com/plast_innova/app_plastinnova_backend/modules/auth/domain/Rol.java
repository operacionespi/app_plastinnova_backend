package co.com.plast_innova.app_plastinnova_backend.modules.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "Rol")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Rol {

    /**
     * Roles de la app de Pedidos. dbo.Rol es compartida (V23): también tiene los de Ahorro y Préstamo (GERENTE,
     * GESTOR, ...) y los de Inventario TI (Administrador, Técnico TI, ...). Pedidos solo muestra y asigna estos, y no
     * toca los de las otras apps. ADMIN es el mismo en todas.
     */
    public static final Set<String> CODIGOS_PEDIDOS = Set.of("ADMIN", "COORDINADOR", "SUPERVISOR", "OPERADOR", "GERENCIA",
            "ALMACENISTA");

    public boolean esDePedidos() {
        return CODIGOS_PEDIDOS.contains(codigo);
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Integer id;

    @Column(name = "codigo", nullable = false, unique = true, length = 50)
    private String codigo;

    @Column(name = "descripcion", length = 255)
    private String descripcion;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "Rol_Permiso",
            joinColumns = @JoinColumn(name = "rol_id"),
            inverseJoinColumns = @JoinColumn(name = "permiso_id")
    )
    private Set<Permiso> permisos = new HashSet<>();
}