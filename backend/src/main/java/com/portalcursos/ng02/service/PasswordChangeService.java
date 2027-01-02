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
    private final LoginAttemptService loginAttemptService;

    /**
     * Troca a senha de um usuário. Exige a senha atual do operador (reautenticação),
     * respeita a hierarquia de níveis, revoga todas as sessões do alvo e registra auditoria
     * sem guardar a senha. Tudo na mesma transação: se a auditoria falhar, a troca é desfeita.
     * noRollbackFor: a falha de senha atual precisa gravar o contador de tentativas mesmo lançando erro.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public void changePassword(User operator, Long targetId, String currentPassword,
                               String newPassword, String reason) {
        User target = userRepository.findById(targetId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado."));

        // Trocar a própria senha não passa pela hierarquia: a regra de nível só vale para alterar terceiros.
        // A reautenticação pela senha atual continua obrigatória.
        boolean proprioUsuario = target.getId().equals(operator.getId());
        if (!proprioUsuario) {
            authorityService.validateAuthority(operator, target);
        }

        if (loginAttemptService.isOperatorBlocked(operator.getId())) {
            throw new BusinessException("Muitas tentativas de confirmação de senha. Aguarde 15 minutos.");
        }
        if (!encoder.matches(currentPassword, operator.getPassword())) {
            loginAttemptService.operatorFailed(operator.getId());
            throw new BusinessException("Senha atual incorreta.");
        }
        loginAttemptService.operatorSucceeded(operator.getId());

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
