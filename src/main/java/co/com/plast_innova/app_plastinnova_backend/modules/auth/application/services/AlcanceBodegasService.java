package co.com.plast_innova.app_plastinnova_backend.modules.auth.application.services;

import co.com.plast_innova.app_plastinnova_backend.modules.auth.domain.Rol;
import co.com.plast_innova.app_plastinnova_backend.modules.auth.domain.Usuario;
import co.com.plast_innova.app_plastinnova_backend.modules.auth.repositories.UsuarioRepository;
import co.com.plast_innova.app_plastinnova_backend.modules.material.domain.Bodega;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * A qué bodegas alcanza un usuario en las solicitudes de material (V29):
 * <ul>
 *   <li>Con bodegas asignadas (almacenes o fábricas): solo esas.</li>
 *   <li>Sin bodegas: todas, salvo si es almacenista y no tiene un rol de supervisión (ADMIN, COORDINADOR,
 *       SUPERVISOR): entonces ninguna, hasta que le asignen sus almacenes.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class AlcanceBodegasService {

    static final String ROL_ALMACENISTA = "ALMACENISTA";
    private static final Set<String> VEN_TODAS = Set.of("ADMIN", "COORDINADOR", "SUPERVISOR");

    private final UsuarioRepository usuarioRepository;

    @Transactional(readOnly = true)
    public AlcanceBodegas de(String email) {
        return usuarioRepository.findByEmailConRolesYBodegas(email).map(AlcanceBodegasService::de)
                .orElse(new AlcanceBodegas(false, Set.of()));
    }

    static AlcanceBodegas de(Usuario usuario) {
        if (!usuario.getBodegas().isEmpty()) {
            return new AlcanceBodegas(false, usuario.getBodegas().stream().map(Bodega::getId)
                    .collect(Collectors.toUnmodifiableSet()));
        }
        Set<String> roles = usuario.getRoles().stream().map(Rol::getCodigo).collect(Collectors.toSet());
        boolean soloAlmacenista = roles.contains(ROL_ALMACENISTA) && roles.stream().noneMatch(VEN_TODAS::contains);
        return soloAlmacenista ? new AlcanceBodegas(false, Set.of()) : AlcanceBodegas.TODAS;
    }
}
