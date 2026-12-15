package co.com.plast_innova.app_plastinnova_backend.modules.auth.application.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Usuario nuevo: la contraseña temporal la genera el sistema. El nombre no se pide: es del empleado que se enlace a la
 * cuenta (dbo.Empleados, V23); mientras no tenga, se muestra el correo.
 */
public record UsuarioCreacionRequestDTO(
        @NotBlank(message = "El correo es obligatorio")
        @Email(message = "El correo no es válido")
        @Size(max = 150, message = "El correo no puede pasar de 150 caracteres")
        String email,

        @NotEmpty(message = "Asigne al menos un rol")
        List<String> roles,

        /** Almacenes y fábricas que atiende (ids); vacío o ausente: ninguna asignada. */
        List<Integer> bodegas
) {}
