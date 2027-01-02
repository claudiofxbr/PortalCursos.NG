package com.portalcursos.ng02.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corpo de PUT /api/v1/users/{id}/password. A senha atual do operador é exigida (reautenticação). */
public record PasswordChangeRequest(
        @NotBlank @Size(max = 120) String currentPassword,
        @NotBlank @Size(min = 12, max = 120) String newPassword,
        @NotBlank @Size(max = 200) String reason
) {
}
