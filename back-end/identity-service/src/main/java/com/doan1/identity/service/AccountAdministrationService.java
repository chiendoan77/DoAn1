package com.doan1.identity.service;

import com.doan1.api.BusinessException;
import com.doan1.api.ErrorCode;
import com.doan1.api.PageResponse;
import com.doan1.api.PaginationUtils;
import com.doan1.identity.dto.request.AccountStatusRequest;
import com.doan1.identity.dto.response.AdminAccountResponse;
import com.doan1.identity.entity.Account;
import com.doan1.identity.entity.AccountStatusHistory;
import com.doan1.identity.enums.AccountStatus;
import com.doan1.identity.repository.AccountRepository;
import com.doan1.identity.repository.AccountStatusHistoryRepository;
import java.time.Clock;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountAdministrationService {
  private final AccountRepository accounts;
  private final AccountStatusHistoryRepository statusHistory;
  private final Clock clock;

  public AccountAdministrationService(
      AccountRepository accounts, AccountStatusHistoryRepository statusHistory, Clock clock) {
    this.accounts = accounts;
    this.statusHistory = statusHistory;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public PageResponse<AdminAccountResponse> listAccounts(int page, int size) {
    Page<Account> result =
        accounts.findAll(
            PageRequest.of(
                PaginationUtils.safePage(page),
                PaginationUtils.safeSize(size),
                Sort.by(Sort.Direction.DESC, "createdAt")));
    return new PageResponse<>(
        result.getContent().stream()
            .map(
                account ->
                    new AdminAccountResponse(
                        account.getId(),
                        account.getEmail(),
                        account.getPhoneNumber(),
                        account.getUsername(),
                        account.getFullName(),
                        account.getRole(),
                        account.getStatus(),
                        account.getCreatedAt()))
            .toList(),
        result.getTotalElements(),
        result.getTotalPages(),
        result.getSize(),
        result.getNumber());
  }

  @Transactional
  public void changeStatus(UUID adminId, UUID accountId, AccountStatusRequest input) {
    Account account =
        accounts
            .findById(accountId)
            .orElseThrow(
                () -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy tài khoản."));
    AccountStatus previousStatus = account.getStatus();
    if (previousStatus == input.status()) return;
    account.setStatus(input.status());
    statusHistory.save(
        new AccountStatusHistory(
            accountId,
            adminId,
            previousStatus,
            input.status(),
            input.reason().trim(),
            clock.instant()));
  }
}
