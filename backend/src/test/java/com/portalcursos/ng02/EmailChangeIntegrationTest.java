package com.portalcursos.ng02;

import com.portalcursos.ng02.exception.BusinessException;
import com.portalcursos.ng02.model.EmailChangeAudit;
import com.portalcursos.ng02.model.Student;
import com.portalcursos.ng02.model.User;
import com.portalcursos.ng02.model.UserSession;
import com.portalcursos.ng02.repository.EmailChangeAuditRepository;
import com.portalcursos.ng02.repository.StudentRepository;
import com.portalcursos.ng02.repository.UserRepository;
import com.portalcursos.ng02.repository.UserSessionRepository;
import com.portalcursos.ng02.service.EmailChangeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Troca de e-mail pelo painel contra Postgres real (Testcontainers) e migrações Flyway reais.
 * Dados de teste fictícios; senhas de teste sem relação com nenhum ambiente.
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
class EmailChangeIntegrationTest {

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

    @Autowired private EmailChangeService emailChangeService;
    @Autowired private UserRepository userRepository;
    @Autowired private UserSessionRepository userSessionRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private EmailChangeAuditRepository auditRepository;
    @Autowired private PasswordEncoder encoder;

    private String sufixo() {
        return String.valueOf(System.nanoTime());
    }

    private User criarAlvo() {
        String s = sufixo();
        return userRepository.save(User.builder()
                .username("alvo-email-" + s)
                .email("antigo" + s + "@teste.invalid")
                .password(encoder.encode("SenhaInicial123!"))
                .build());
    }

    private User operadorRoot() {
        return userRepository.findByUsername("rootmaster").orElseThrow();
    }

    private Student criarAlunoVinculado(User alvo, String email) {
        String s = sufixo();
        return studentRepository.save(Student.builder()
                .registrationNumber("MAT" + s)
                .fullName("Aluno Teste " + s)
                .email(email)
                .cpf(String.format("%011d", Long.parseLong(s.substring(0, Math.min(10, s.length())))))
                .user(alvo)
                .build());
    }

    @Test
    void trocaComSincronizacaoAtualizaUsuarioAlunoRevogaSessoesEAudita() {
        User alvo = criarAlvo();
        Student aluno = criarAlunoVinculado(alvo, alvo.getEmail());
        String novo = "novo" + sufixo() + "@teste.invalid";
        userSessionRepository.save(UserSession.builder()
                .user(alvo)
                .refreshToken("sessao-" + sufixo())
                .expiryDate(Instant.now().plusSeconds(3600))
                .build());
        userSessionRepository.flush();

        emailChangeService.changeEmail(operadorRoot(), alvo.getId(), ROOT_PASSWORD, novo, true, "Correção de cadastro");

        assertThat(userRepository.findById(alvo.getId()).orElseThrow().getEmail()).isEqualTo(novo);
        assertThat(studentRepository.findById(aluno.getId()).orElseThrow().getEmail()).isEqualTo(novo);
        assertThat(userSessionRepository.findAll())
                .noneMatch(s -> s.getUser().getId().equals(alvo.getId()));

        EmailChangeAudit registro = auditRepository.findAll().stream()
                .filter(a -> alvo.getId().equals(a.getTargetUserId()))
                .findFirst().orElseThrow();
        assertThat(registro.getNewEmail()).isEqualTo(novo);
        assertThat(registro.isStudentSynced()).isTrue();
        assertThat(registro.getReason()).isEqualTo("Correção de cadastro");
    }

    @Test
    void trocaSemSincronizacaoMantemEmailDoAluno() {
        User alvo = criarAlvo();
        String emailAluno = "aluno" + sufixo() + "@teste.invalid";
        Student aluno = criarAlunoVinculado(alvo, emailAluno);
        String novo = "novo" + sufixo() + "@teste.invalid";

        emailChangeService.changeEmail(operadorRoot(), alvo.getId(), ROOT_PASSWORD, novo, false, "Teste");

        assertThat(userRepository.findById(alvo.getId()).orElseThrow().getEmail()).isEqualTo(novo);
        assertThat(studentRepository.findById(aluno.getId()).orElseThrow().getEmail()).isEqualTo(emailAluno);
    }

    @Test
    void senhaAtualErradaNaoAlteraEmail() {
        User alvo = criarAlvo();
        String antigo = alvo.getEmail();

        assertThatThrownBy(() -> emailChangeService.changeEmail(operadorRoot(), alvo.getId(), "senha-errada-123",
                "novo" + sufixo() + "@teste.invalid", false, "teste"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Senha atual incorreta.");

        assertThat(userRepository.findById(alvo.getId()).orElseThrow().getEmail()).isEqualTo(antigo);
    }

    @Test
    void aposCincoSenhasAtuaisErradasTrocaDeEmailFicaBloqueada() {
        User alvo = criarAlvo();
        String antigo = alvo.getEmail();
        User operador = operadorRoot();

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> emailChangeService.changeEmail(operador, alvo.getId(), "senha-errada-123",
                    "novo" + sufixo() + "@teste.invalid", false, "teste"))
                    .isInstanceOf(BusinessException.class)
                    .hasMessage("Senha atual incorreta.");
        }

        assertThatThrownBy(() -> emailChangeService.changeEmail(operador, alvo.getId(), ROOT_PASSWORD,
                "novo" + sufixo() + "@teste.invalid", false, "teste"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Muitas tentativas de confirmação de senha. Aguarde 15 minutos.");

        assertThat(userRepository.findById(alvo.getId()).orElseThrow().getEmail()).isEqualTo(antigo);
    }

    @Test
    void emailJaUsadoPorOutraContaEhRecusado() {
        User alvo = criarAlvo();
        User outro = criarAlvo();

        assertThatThrownBy(() -> emailChangeService.changeEmail(operadorRoot(), alvo.getId(), ROOT_PASSWORD,
                outro.getEmail(), false, "teste"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Este e-mail já está em uso por outra conta.");
    }

    @Test
    void emailJaUsadoPorAlunoAtivoEhRecusadoQuandoSincroniza() {
        User alvo = criarAlvo();
        criarAlunoVinculado(alvo, alvo.getEmail());
        String emailOutroAluno = "outro" + sufixo() + "@teste.invalid";
        criarAlunoVinculado(criarAlvo(), emailOutroAluno);

        assertThatThrownBy(() -> emailChangeService.changeEmail(operadorRoot(), alvo.getId(), ROOT_PASSWORD,
                emailOutroAluno, true, "teste"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Este e-mail já está em uso por outro aluno ativo.");
    }
}
