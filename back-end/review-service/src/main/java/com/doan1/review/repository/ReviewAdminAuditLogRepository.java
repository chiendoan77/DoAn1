package com.doan1.review.repository;

import com.doan1.review.entity.ReviewAdminAuditLog;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewAdminAuditLogRepository extends JpaRepository<ReviewAdminAuditLog, UUID> {}
