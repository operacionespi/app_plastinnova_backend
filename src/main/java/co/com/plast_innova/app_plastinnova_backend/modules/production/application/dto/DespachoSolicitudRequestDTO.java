package co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Despacho completo de la solicitud. Opcional: el slot del almacén de donde sale primero cada línea; las demás salen de
 * los slots con más saldo.
 */
public record DespachoSolicitudRequestDTO(@Valid List<SlotLinea> slots) {

    public record SlotLinea(@NotNull Long lineaId, @NotNull Integer slotId) {}
}
