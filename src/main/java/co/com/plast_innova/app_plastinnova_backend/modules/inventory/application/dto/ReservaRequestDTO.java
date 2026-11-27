package co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Cantidad que queda comprometida para la línea (reemplaza la anterior) y su bodega; 0 la libera. */
public record ReservaRequestDTO(
        @NotNull(message = "La cantidad es obligatoria")
        @PositiveOrZero(message = "La cantidad no puede ser negativa")
        @Digits(integer = 12, fraction = 6, message = "La cantidad admite hasta 6 decimales")
        BigDecimal cantidad,
        /** Bodega de la reserva; sin ella, la de la reserva actual o la de producto terminado del tipo de la línea. */
        @Size(max = 20, message = "El código de bodega admite hasta 20 caracteres")
        String bodega
) {}
