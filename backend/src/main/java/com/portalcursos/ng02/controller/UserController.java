package com.portalcursos.ng02.controller;

import com.portalcursos.ng02.model.User;
import com.portalcursos.ng02.service.AuthorityHierarchyService;
import com.portalcursos.ng02.dto.EmailChangeRequest;
import com.portalcursos.ng02.service.EmailChangeService;
import com.portalcursos.ng02.service.LoginAttemptService;
import com.portalcursos.ng02.service.PasswordChangeService;
import com.portalcursos.ng02.service.StorageService;
import com.portalcursos.ng02.service.UserService;
import com.portalcursos.ng02.dto.MessageResponse;
import com.portalcursos.ng02.dto.PasswordChangeRequest;
import com.portalcursos.ng02.repository.LoginAttemptRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Set;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final StorageService storageService;
    private final LoginAttemptRepository loginAttemptRepository;
    private final PasswordChangeService passwordChangeService;
    private final EmailChangeService emailChangeService;
    private final AuthorityHierarchyService authorityService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ROOT_MASTER', 'ADMIN', 'COORDENADOR', 'SECRETARIA')")
    public ResponseEntity<?> getAllUsers() {
        return ResponseEntity.ok(userService.getAllUsers());
    }

    // Criar, mudar roles e excluir usuário são ações de governança: só administrador. A hierarquia de níveis
    // (AuthorityHierarchyService) continua valendo entre eles. A listagem segue aberta a quem já a via.
    @PostMapping(consumes = {"multipart/form-data"})
    @PreAuthorize("hasAnyRole('ROOT_MASTER', 'ADMIN')")
    public ResponseEntity<?> createUser(
            @RequestParam("username") String username,
            @RequestParam("email") String email,
            @RequestParam("password") String password,
            @RequestParam("roles") Set<String> roles,
            @RequestParam(value = "fullName", required = false) String fullName,
            @RequestParam(value = "position", required = false) String position,
            @RequestParam(value = "department", required = false) String department,
            @RequestParam(value = "foto3x4File", required = false) MultipartFile foto3x4File
    ) throws java.io.IOException {
        String fotoPath = null;
        if (foto3x4File != null && !foto3x4File.isEmpty()) {
            fotoPath = storageService.store(foto3x4File, "staff-photos");
        }

        User user = User.builder()
                .username(username)
                .email(email)
                .password(password)
                .fotoUrl(fotoPath)
                .build();

        return ResponseEntity.ok(userService.createUser(user, roles, fullName, position, department));
    }

    @PutMapping("/{id}/roles")
    @PreAuthorize("hasAnyRole('ROOT_MASTER', 'ADMIN')")
    public ResponseEntity<?> updateUserRoles(@PathVariable Long id, @RequestBody Set<String> roles) {
        return ResponseEntity.ok(userService.updateUserRoles(id, roles));
    }

    // Troca de senha pelo painel administrativo. Exige a senha atual do operador, respeita a hierarquia
    // e revoga as sessões do alvo. Não há endpoint que devolva a senha ou o hash.
    @PutMapping("/{id}/password")
    @PreAuthorize("hasAnyRole('ROOT_MASTER', 'ADMIN')")
    public ResponseEntity<?> changePassword(@PathVariable Long id, @Valid @RequestBody PasswordChangeRequest body) {
        User operator = authorityService.getCurrentUser();
        passwordChangeService.changePassword(operator, id, body.currentPassword(), body.newPassword(), body.reason());
        return ResponseEntity.ok(new MessageResponse("Senha alterada. As sessões do usuário foram encerradas."));
    }

    // Troca de e-mail pelo painel. Exige a senha atual do operador, respeita a hierarquia e revoga as sessões do alvo.
    @PutMapping("/{id}/email")
    @PreAuthorize("hasAnyRole('ROOT_MASTER', 'ADMIN')")
    public ResponseEntity<?> changeEmail(@PathVariable Long id, @Valid @RequestBody EmailChangeRequest body) {
        User operator = authorityService.getCurrentUser();
        emailChangeService.changeEmail(operator, id, body.currentPassword(), body.newEmail().trim(),
                body.syncStudentEmail(), body.reason());
        return ResponseEntity.ok(new MessageResponse("E-mail alterado. As sessões do usuário foram encerradas."));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ROOT_MASTER', 'ADMIN')")
    public ResponseEntity<?> deleteUser(@PathVariable Long id) {
        userService.deleteUser(id);
        return ResponseEntity.ok(new MessageResponse("Usuário removido com sucesso"));
    }

    @DeleteMapping("/security/unblock-ip/{ip}")
    @PreAuthorize("hasAnyRole('ROOT_MASTER', 'ADMIN')")
    public ResponseEntity<?> unblockIp(@PathVariable String ip) {
        if (!loginAttemptRepository.existsById(ip)) {
            return ResponseEntity.ok(new MessageResponse("IP não possui bloqueio registrado: " + ip));
        }
        loginAttemptRepository.deleteById(ip);
        return ResponseEntity.ok(new MessageResponse("IP desbloqueado: " + ip));
    }

    @DeleteMapping("/security/clear-all-blocks")
    @PreAuthorize("hasRole('ROOT_MASTER')")
    public ResponseEntity<?> clearAllBlocks() {
        loginAttemptRepository.deleteAll();
        return ResponseEntity.ok(new MessageResponse("Todos os bloqueios de IP foram removidos."));
    }
}
