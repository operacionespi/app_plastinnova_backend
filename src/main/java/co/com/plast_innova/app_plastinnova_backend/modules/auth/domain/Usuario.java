package co.com.plast_innova.app_plastinnova_backend.modules.auth.domain;

import co.com.plast_innova.app_plastinnova_backend.modules.material.domain.Bodega;
import co.com.plast_innova.app_plastinnova_backend.shared.domain.EntidadAuditable;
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
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import org.hibernate.annotations.Formula;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "Usuario")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true, callSuper = false)
public class Usuario extends EntidadAuditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Integer id;

    @Column(name = "email", nullable = false, unique = true, length = 150)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    /**
     * Nombre del empleado enlazado a la cuenta (dbo.Empleados.id_usuario, único). Desde V23 el nombre es del empleado,
     * no de la cuenta: se lee aquí y lo administra la app de Ahorro y Préstamo. Sin empleado, el correo.
     */
    @Formula("COALESCE((SELECT CONCAT(emp.nombres, ' ', emp.apellidos) FROM dbo.Empleados emp"
            + " WHERE emp.id_usuario = id), email)")
    @Setter(AccessLevel.NONE)
    private String nombreCompleto;

    @Column(name = "activo", nullable = false)
    private Boolean activo = true;

    /** Entra con una contraseña temporal: sin permisos hasta que la cambie (V12). */
    @Column(name = "debe_cambiar_contrasena", nullable = false)
    private Boolean debeCambiarContrasena = false;

    /** Los tokens emitidos antes (UTC) ya no sirven: se fija al restablecer la contraseña o desactivar (V12). */
    @Column(name = "sesiones_validas_desde")
    private LocalDateTime sesionesValidasDesde;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "Usuario_Rol",
            joinColumns = @JoinColumn(name = "usuario_id"),
            inverseJoinColumns = @JoinColumn(name = "rol_id")
    )
    private Set<Rol> roles = new HashSet<>();

    /**
     * Almacenes y fábricas que atiende (V29): con alguna, solo ve y opera las solicitudes de material que salen de ellas o
     * llegan a ellas. Ver {@code AlcanceBodegas}.
     */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "Usuario_Bodega",
            joinColumns = @JoinColumn(name = "usuario_id"),
            inverseJoinColumns = @JoinColumn(name = "bodega_id")
    )
    private Set<Bodega> bodegas = new HashSet<>();

    /** Recién creada la cuenta la fórmula aún no se ha leído: no tiene empleado, así que su nombre es el correo. */
    public String getNombreCompleto() {
        return nombreCompleto != null ? nombreCompleto : email;
    }
}