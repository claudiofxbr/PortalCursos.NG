package com.portalcursos.ng02.service;

import com.portalcursos.ng02.exception.BusinessException;
import com.portalcursos.ng02.exception.ResourceNotFoundException;
import com.portalcursos.ng02.model.PasswordChangeAudit;
import com.portalcursos.ng02.model.User;
import com.portalcursos.ng02.repository.PasswordChangeAuditRepository;
import com.portalcursos.ng02.repository.UserRepository;
import com.portalcursos.ng02.repository.UserSessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PasswordChangeService {

    private final UserRepository userRepository;
    private final UserSessionRepository userSessionRepository;
    private final PasswordChangeAuditRepository auditRepository;
    private final AuthorityHierarchyService authorityService;
    private final PasswordEncoder encoder;

    /**
     * Troca a senha de um usuário. Exige a senha atual do operador (reautenticação),
     * respeita a hierarquia de níveis, revoga todas as sessões do alvo e registra auditoria
     * sem guardar a senha. Tudo na mesma transação: se a auditoria falhar, a troca é desfeita.
     */
    @Transactional
    public void changePassword(User operator, Long targetId, String currentPassword,
                               String newPassword, String reason) {
        User target = userRepository.findById(targetId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado."));

        authorityService.validateAuthority(operator, target);

        if (!encoder.matches(currentPassword, operator.getPassword())) {
            throw new BusinessException("Senha atual incorreta.");
        }

        target.setPassword(encoder.encode(newPassword));
        userRepository.save(target);
        userSessionRepository.deleteByUser(target);

        auditRepository.save(PasswordChangeAudit.builder()
                .targetUserId(target.getId())
                .targetUsername(target.getUsername())
                .operatorUserId(operator.getId())
                .operatorUsername(operator.getUsername())
                .reason(reason)
                .build());
    }
}
