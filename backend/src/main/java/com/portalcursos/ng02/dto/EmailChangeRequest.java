package com.portalcursos.ng02.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Corpo de PUT /api/v1/users/{id}/email. A senha atual do operador é exigida (reautenticação).
 * syncStudentEmail: quando true, o cadastro de aluno ativo vinculado recebe o mesmo e-mail.
 */
public record EmailChangeRequest(
        @NotBlank @Size(max = 120) String currentPassword,
        @NotBlank @Email @Size(max = 100) String newEmail,
        @NotNull Boolean syncStudentEmail,
        @NotBlank @Size(max = 200) String reason
) {
}
