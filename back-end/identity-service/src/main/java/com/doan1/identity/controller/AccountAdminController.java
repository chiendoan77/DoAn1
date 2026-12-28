package com.doan1.identity.controller;

import com.doan1.api.PageResponse;
import com.doan1.identity.dto.request.AccountStatusRequest;
import com.doan1.identity.dto.response.AdminAccountResponse;
import com.doan1.identity.security.JwtTokenService;
import com.doan1.identity.service.AccountAdministrationService;
import com.doan1.security.RequiresRole;
import com.doan1.security.Roles;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/users")
@RequiresRole(Roles.ADMIN)
public class AccountAdminController {
  private final AccountAdministrationService administration;
  private final JwtTokenService tokens;

  public AccountAdminController(
      AccountAdministrationService administration, JwtTokenService tokens) {
    this.administration = administration;
    this.tokens = tokens;
  }

  @GetMapping
  public PageResponse<AdminAccountResponse> listAccounts(
      HttpServletRequest request,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return administration.listAccounts(page, size);
  }

  @PatchMapping("/{accountId}/status")
  public void changeStatus(
      HttpServletRequest request,
      @PathVariable UUID accountId,
      @Valid @RequestBody AccountStatusRequest input) {
    administration.changeStatus(tokens.authenticate(request).accountId(), accountId, input);
  }
}
