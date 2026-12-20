package com.doan1.identity.repository;

import com.doan1.identity.entity.Account;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountRepository extends JpaRepository<Account, UUID> {
  Page<Account> findAll(Pageable pageable);

  boolean existsByEmailIgnoreCase(String email);

  boolean existsByPhoneNumber(String phoneNumber);

  boolean existsByUsernameIgnoreCase(String username);

  Optional<Account> findByEmailIgnoreCase(String email);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select account from Account account where lower(account.email) = lower(:email)")
  Optional<Account> findByEmailIgnoreCaseForUpdate(@Param("email") String email);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select account from Account account where account.id = :id")
  Optional<Account> findByIdForUpdate(@Param("id") UUID id);

  Optional<Account> findByPhoneNumber(String phoneNumber);
}
