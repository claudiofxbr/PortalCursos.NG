package com.portalcursos.ng02;

import com.portalcursos.ng02.exception.BusinessException;
import com.portalcursos.ng02.model.PasswordChangeAudit;
import com.portalcursos.ng02.model.Role;
import com.portalcursos.ng02.model.User;
import com.portalcursos.ng02.repository.RoleRepository;
import org.springframework.security.access.AccessDeniedException;
import java.util.HashSet;
import java.util.Set;
import com.portalcursos.ng02.model.UserSession;
import com.portalcursos.ng02.repository.PasswordChangeAuditRepository;
import com.portalcursos.ng02.repository.UserRepository;
import com.portalcursos.ng02.repository.UserSessionRepository;
import com.portalcursos.ng02.service.PasswordChangeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Troca de senha pelo painel contra Postgres real (Testcontainers), com as migrations Flyway reais.
 * Um mock não executa o SQL de revogação de sessões nem a FK da tabela de auditoria.
 * Senhas de teste aqui são valores fictícios, sem relação com nenhum ambiente.
 */
@Testcontainers
@SpringBootTest(properties = {
    "APP_JWT_SECRET=ZXhhbXBsZS1zZWNyZXQta2V5LXdpdGgtZW5vdWdoLWxlbmd0aC1mb3ItYmFzZTY0LWVuY29kaW5nLXByb3Blcmx5",
    "APP_JWT_EXPIRATION=900000",
    "APP_ROOT_PASSWORD=TestRootPass123!",
    "APP_ADMIN_PASSWORD=TestAdminPass123!",
    "spring.flyway.enabled=true",
    "spring.jpa.hibernate.ddl-auto=none",
    "spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect"
})
@Transactional
@DirtiesContext
class PasswordChangeIntegrationTest {

    private static final String ROOT_PASSWORD = "TestRootPass123!";

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
    }

    @Autowired private PasswordChangeService passwordChangeService;
    @Autowired private UserRepository userRepository;
    @Autowired private UserSessionRepository userSessionRepository;
    @Autowired private PasswordChangeAuditRepository auditRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder encoder;

    private User criarAlvo(String senhaInicial) {
        return userRepository.save(User.builder()
                .username("alvo-senha-" + System.nanoTime())
                .email("alvo" + System.nanoTime() + "@teste.invalid")
                .password(encoder.encode(senhaInicial))
                .build());
    }

    private User operadorRoot() {
        return userRepository.findByUsername("rootmaster").orElseThrow();
    }

    @Test
    void trocaComSenhaAtualCorretaGravaHashRevogaSessoesEAuditaSemSenha() {
        User alvo = criarAlvo("SenhaInicial123!");
        userSessionRepository.save(UserSession.builder()
                .user(alvo)
                .refreshToken("sessao-" + System.nanoTime())
                .expiryDate(Instant.now().plusSeconds(3600))
                .build());
        userSessionRepository.flush();

        passwordChangeService.changePassword(operadorRoot(), alvo.getId(),
                ROOT_PASSWORD, "NovaSenhaSegura123!", "Rotação de teste");

        User recarregado = userRepository.findById(alvo.getId()).orElseThrow();
        assertThat(encoder.matches("NovaSenhaSegura123!", recarregado.getPassword())).isTrue();
        assertThat(encoder.matches("SenhaInicial123!", recarregado.getPassword())).isFalse();
        assertThat(userSessionRepository.findAll())
                .noneMatch(s -> s.getUser().getId().equals(alvo.getId()));

        PasswordChangeAudit registro = auditRepository.findAll().stream()
                .filter(a -> alvo.getId().equals(a.getTargetUserId()))
                .findFirst().orElseThrow();
        assertThat(registro.getReason()).isEqualTo("Rotação de teste");
        assertThat(registro.getOperatorUsername()).isEqualTo("rootmaster");
        assertThat(registro.getTargetUsername()).isEqualTo(alvo.getUsername());
        assertThat(registro.getCreatedAt()).isNotNull();
    }

    @Test
    void adminTrocaAPropriaSenhaComSenhaAtualCorreta() {
        Role roleAdmin = roleRepository.findByName(Role.ERole.ROLE_ADMIN).orElseThrow();
        String s = String.valueOf(System.nanoTime());
        User admin = userRepository.save(User.builder()
                .username("admin-proprio-" + s)
                .email("admin" + s + "@teste.invalid")
                .password(encoder.encode("SenhaAtualAdmin123!"))
                .roles(new HashSet<>(Set.of(roleAdmin)))
                .build());

        passwordChangeService.changePassword(admin, admin.getId(),
                "SenhaAtualAdmin123!", "NovaSenhaAdmin123!", "Troca pessoal");

        User recarregado = userRepository.findById(admin.getId()).orElseThrow();
        assertThat(encoder.matches("NovaSenhaAdmin123!", recarregado.getPassword())).isTrue();
        assertThat(auditRepository.findAll()).anyMatch(a -> admin.getId().equals(a.getTargetUserId())
                && "admin-proprio-".concat(s).equals(a.getOperatorUsername()));
    }

    @Test
    void adminNaoTrocaSenhaDeOutroAdminDeMesmoNivel() {
        Role roleAdmin = roleRepository.findByName(Role.ERole.ROLE_ADMIN).orElseThrow();
        String s = String.valueOf(System.nanoTime());
        User operador = userRepository.save(User.builder()
                .username("op-admin-" + s)
                .email("op" + s + "@teste.invalid")
                .password(encoder.encode("SenhaAtualAdmin123!"))
                .roles(new HashSet<>(Set.of(roleAdmin)))
                .build());
        User outro = userRepository.save(User.builder()
                .username("outro-admin-" + s)
                .email("outro" + s + "@teste.invalid")
                .password(encoder.encode("SenhaOutra123!"))
                .roles(new HashSet<>(Set.of(roleAdmin)))
                .build());

        assertThatThrownBy(() -> passwordChangeService.changePassword(operador, outro.getId(),
                "SenhaAtualAdmin123!", "NovaSenhaAdmin123!", "teste"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void aposCincoSenhasAtuaisErradasOperadorFicaBloqueadoMesmoComSenhaCorreta() {
        User alvo = criarAlvo("SenhaInicial123!");
        User operador = operadorRoot();

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> passwordChangeService.changePassword(operador, alvo.getId(),
                    "senha-errada-123", "NovaSenhaSegura123!", "teste"))
                    .isInstanceOf(BusinessException.class)
                    .hasMessage("Senha atual incorreta.");
        }

        assertThatThrownBy(() -> passwordChangeService.changePassword(operador, alvo.getId(),
                ROOT_PASSWORD, "NovaSenhaSegura123!", "teste"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Muitas tentativas de confirmação de senha. Aguarde 15 minutos.");

        User recarregado = userRepository.findById(alvo.getId()).orElseThrow();
        assertThat(encoder.matches("SenhaInicial123!", recarregado.getPassword())).isTrue();
    }

    @Test
    void senhaAtualErradaNaoAlteraSenhaNemGravaAuditoria() {
        User alvo = criarAlvo("SenhaInicial123!");
        long auditoriasAntes = auditRepository.count();

        assertThatThrownBy(() -> passwordChangeService.changePassword(operadorRoot(), alvo.getId(),
                "senha-errada-123", "NovaSenhaSegura123!", "teste"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Senha atual incorreta.");

        User recarregado = userRepository.findById(alvo.getId()).orElseThrow();
        assertThat(encoder.matches("SenhaInicial123!", recarregado.getPassword())).isTrue();
        assertThat(auditRepository.count()).isEqualTo(auditoriasAntes);
    }
}
