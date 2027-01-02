package com.portalcursos.ng02.service;

import com.portalcursos.ng02.exception.BusinessException;
import com.portalcursos.ng02.exception.ResourceNotFoundException;
import com.portalcursos.ng02.model.EmailChangeAudit;
import com.portalcursos.ng02.model.Student;
import com.portalcursos.ng02.model.User;
import com.portalcursos.ng02.repository.EmailChangeAuditRepository;
import com.portalcursos.ng02.repository.StudentRepository;
import com.portalcursos.ng02.repository.UserRepository;
import com.portalcursos.ng02.repository.UserSessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class EmailChangeService {

    private final UserRepository userRepository;
    private final UserSessionRepository userSessionRepository;
    private final StudentRepository studentRepository;
    private final EmailChangeAuditRepository auditRepository;
    private final AuthorityHierarchyService authorityService;
    private final PasswordEncoder encoder;
    private final LoginAttemptService loginAttemptService;

    /**
     * Troca o e-mail de um usuário. Exige a senha atual do operador, respeita a hierarquia,
     * checa conflitos antes de gravar, revoga as sessões do alvo e audita.
     * Se syncStudentEmail for true e houver aluno ativo vinculado, o e-mail do aluno também é trocado.
     * noRollbackFor: a falha de senha atual precisa gravar o contador de tentativas mesmo lançando erro.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public void changeEmail(User operator, Long targetId, String currentPassword,
                            String newEmail, boolean syncStudentEmail, String reason) {
        User target = userRepository.findById(targetId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado."));

        authorityService.validateAuthority(operator, target);

        if (loginAttemptService.isOperatorBlocked(operator.getId())) {
            throw new BusinessException("Muitas tentativas de confirmação de senha. Aguarde 15 minutos.");
        }
        if (!encoder.matches(currentPassword, operator.getPassword())) {
            loginAttemptService.operatorFailed(operator.getId());
            throw new BusinessException("Senha atual incorreta.");
        }
        loginAttemptService.operatorSucceeded(operator.getId());
        if (newEmail.equalsIgnoreCase(target.getEmail())) {
            throw new BusinessException("O novo e-mail é igual ao atual.");
        }
        if (userRepository.existsByEmail(newEmail)) {
            throw new BusinessException("Este e-mail já está em uso por outra conta.");
        }

        Optional<Student> student = syncStudentEmail
                ? studentRepository.findByUserId(target.getId())
                : Optional.empty();
        if (student.isPresent() && !newEmail.equalsIgnoreCase(student.get().getEmail())
                && studentRepository.existsByEmailGlobal(newEmail)) {
            throw new BusinessException("Este e-mail já está em uso por outro aluno ativo.");
        }

        String oldEmail = target.getEmail();
        target.setEmail(newEmail);
        userRepository.save(target);

        student.ifPresent(s -> {
            s.setEmail(newEmail);
            studentRepository.save(s);
        });

        userSessionRepository.deleteByUser(target);

        auditRepository.save(EmailChangeAudit.builder()
                .targetUserId(target.getId())
                .targetUsername(target.getUsername())
                .operatorUserId(operator.getId())
                .operatorUsername(operator.getUsername())
                .oldEmail(oldEmail)
                .newEmail(newEmail)
                .studentSynced(student.isPresent())
                .reason(reason)
                .build());
    }
}
