package com.doan1.identity.controller;

import com.doan1.api.PageResponse;
import com.doan1.api.PaginationUtils;
import com.doan1.identity.dto.request.AccountStatusRequest;
import com.doan1.identity.dto.response.AdminAccountResponse;
import com.doan1.identity.entity.Account;
import com.doan1.identity.entity.AccountStatusHistory;
import com.doan1.identity.enums.AccountStatus;
import com.doan1.identity.repository.AccountRepository;
import com.doan1.identity.repository.AccountStatusHistoryRepository;
import com.doan1.identity.security.JwtTokenService;
import com.doan1.security.RequiresRole;
import com.doan1.security.Roles;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Clock;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin/users")
@RequiresRole(Roles.ADMIN)
public class AccountAdminController {
  private final AccountRepository accounts;
  private final AccountStatusHistoryRepository statusHistory;
  private final JwtTokenService tokens;
  private final Clock clock;

  public AccountAdminController(
      AccountRepository accounts,
      AccountStatusHistoryRepository statusHistory,
      JwtTokenService tokens,
      Clock clock) {
    this.accounts = accounts;
    this.statusHistory = statusHistory;
    this.tokens = tokens;
    this.clock = clock;
  }

  @GetMapping
  @Transactional(readOnly = true)
  public PageResponse<AdminAccountResponse> listAccounts(
      HttpServletRequest request,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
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

  @PatchMapping("/{accountId}/status")
  @Transactional
  public void changeStatus(
      HttpServletRequest request,
      @PathVariable UUID accountId,
      @Valid @RequestBody AccountStatusRequest input) {
    var admin = tokens.authenticate(request);
    Account account =
        accounts
            .findById(accountId)
            .orElseThrow(
                () ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tài khoản."));
    AccountStatus previousStatus = account.getStatus();
    if (previousStatus == input.status()) return;
    account.setStatus(input.status());
    statusHistory.save(
        new AccountStatusHistory(
            accountId,
            admin.accountId(),
            previousStatus,
            input.status(),
            input.reason().trim(),
            clock.instant()));
  }
}
