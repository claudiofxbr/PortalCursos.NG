package com.portalcursos.ng02.repository;

import com.portalcursos.ng02.model.EmailChangeAudit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface EmailChangeAuditRepository extends JpaRepository<EmailChangeAudit, Long> {
}
