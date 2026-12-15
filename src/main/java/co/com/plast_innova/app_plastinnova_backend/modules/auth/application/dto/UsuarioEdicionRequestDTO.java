package co.com.plast_innova.app_plastinnova_backend.modules.auth.application.dto;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * El correo no cambia: es el identificador con el que el usuario ingresa. El nombre tampoco se edita aquí: es del
 * empleado enlazado a la cuenta (dbo.Empleados, V23).
 */
public record UsuarioEdicionRequestDTO(
        @NotEmpty(message = "Asigne al menos un rol")
        List<String> roles,

        /** Almacenes y fábricas que atiende (ids); vacío o ausente: ninguna asignada. */
        List<Integer> bodegas
) {}
