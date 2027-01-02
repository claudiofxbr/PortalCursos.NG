package com.portalcursos.ng02.repository;

import com.portalcursos.ng02.model.PasswordChangeAudit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PasswordChangeAuditRepository extends JpaRepository<PasswordChangeAudit, Long> {
}
