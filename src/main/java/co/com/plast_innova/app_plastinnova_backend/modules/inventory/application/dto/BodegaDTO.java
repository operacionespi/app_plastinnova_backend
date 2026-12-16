package co.com.plast_innova.app_plastinnova_backend.modules.inventory.application.dto;

import co.com.plast_innova.app_plastinnova_backend.modules.material.domain.Bodega;
import co.com.plast_innova.app_plastinnova_backend.modules.material.domain.TipoBodega;

public record BodegaDTO(Integer id, String codigo, String descripcion, TipoBodega tipo) {
    public static BodegaDTO de(Bodega b) {
        return new BodegaDTO(b.getId(), b.getCodigo(), b.getDescripcion(), b.getTipo());
    }
}
