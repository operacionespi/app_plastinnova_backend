package co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto;

import java.math.BigDecimal;

/** Saldo de un componente en un slot del almacén que despacha. */
public record SaldoSlotDTO(Integer slotId, String slotCodigo, BigDecimal cantidad) {}
