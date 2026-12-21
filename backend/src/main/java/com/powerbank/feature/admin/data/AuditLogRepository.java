package com.powerbank.feature.admin.data;

import com.powerbank.feature.admin.data.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {}
