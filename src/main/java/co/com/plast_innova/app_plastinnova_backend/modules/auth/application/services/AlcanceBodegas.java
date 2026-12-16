package co.com.plast_innova.app_plastinnova_backend.modules.auth.application.services;

import co.com.plast_innova.app_plastinnova_backend.modules.material.domain.Bodega;

import java.util.Set;

/**
 * Bodegas en las que un usuario ve y opera las solicitudes de material (V29).
 *
 * @param todas sin límite: no tiene bodegas asignadas y no es solo almacenista
 * @param ids   sus bodegas cuando no son todas; vacío = ninguna (almacenista sin bodegas)
 */
public record AlcanceBodegas(boolean todas, Set<Integer> ids) {

    public static final AlcanceBodegas TODAS = new AlcanceBodegas(true, Set.of());

    public boolean incluye(Bodega bodega) {
        return todas || ids.contains(bodega.getId());
    }

    /** Almacenista sin bodegas asignadas: no ve ninguna solicitud. */
    public boolean ninguna() {
        return !todas && ids.isEmpty();
    }
}
