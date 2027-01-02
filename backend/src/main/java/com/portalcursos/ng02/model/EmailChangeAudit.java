package com.portalcursos.ng02.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Registro imutável de troca de e-mail. Nunca guarda senha nem hash. */
@Entity
@Table(name = "email_change_audit")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmailChangeAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "target_user_id")
    private Long targetUserId;

    @Column(name = "target_username", nullable = false, length = 100)
    private String targetUsername;

    @Column(name = "operator_user_id")
    private Long operatorUserId;

    @Column(name = "operator_username", nullable = false, length = 100)
    private String operatorUsername;

    @Column(name = "old_email", nullable = false, length = 100)
    private String oldEmail;

    @Column(name = "new_email", nullable = false, length = 100)
    private String newEmail;

    @Column(name = "student_synced", nullable = false)
    private boolean studentSynced;

    @Column(nullable = false, length = 200)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
