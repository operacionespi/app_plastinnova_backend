package co.com.plast_innova.app_plastinnova_backend.modules.production.application.dto;


import java.util.List;

/** Una ruta del catálogo: sus pasos en orden (después del último, el almacén) y cuántos ítems la siguen. */
public record RutaProduccionDTO(
        Integer id,
        String nombre,
        String descripcion,
        boolean activa,
        List<PasoRutaDTO> pasos,
        long items
) {}
