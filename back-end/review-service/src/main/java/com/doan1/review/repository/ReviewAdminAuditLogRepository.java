package com.doan1.review.repository;

import com.doan1.review.entity.ReviewAdminAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ReviewAdminAuditLogRepository extends JpaRepository<ReviewAdminAuditLog, UUID> {
}
