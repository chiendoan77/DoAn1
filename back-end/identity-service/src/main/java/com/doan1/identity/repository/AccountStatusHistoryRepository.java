package com.doan1.identity.repository;

import com.doan1.identity.entity.AccountStatusHistory;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountStatusHistoryRepository extends JpaRepository<AccountStatusHistory, UUID> {}
