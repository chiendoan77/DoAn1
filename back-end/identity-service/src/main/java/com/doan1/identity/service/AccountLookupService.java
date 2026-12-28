package com.doan1.identity.service;

import com.doan1.api.BusinessException;
import com.doan1.api.ErrorCode;
import com.doan1.identity.dto.response.InternalAccountEmailResponse;
import com.doan1.identity.dto.response.InternalAccountStatusResponse;
import com.doan1.identity.entity.Account;
import com.doan1.identity.enums.AccountStatus;
import com.doan1.identity.repository.AccountRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class AccountLookupService {
  private final AccountRepository accounts;

  public AccountLookupService(AccountRepository accounts) {
    this.accounts = accounts;
  }

  public InternalAccountStatusResponse getStatus(UUID accountId) {
    Account account = account(accountId);
    AccountStatus status = account.getStatus();
    return new InternalAccountStatusResponse(
        status, account.getRole() == null ? null : account.getRole().name());
  }

  public InternalAccountEmailResponse getEmail(UUID accountId) {
    return new InternalAccountEmailResponse(account(accountId).getEmail());
  }

  private Account account(UUID accountId) {
    return accounts
        .findById(accountId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Account not found."));
  }
}
