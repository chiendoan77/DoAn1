package com.doan1.catalog.controller.admin;

import com.doan1.api.PageResponse;
import com.doan1.catalog.dto.request.RejectPackageRequest;
import com.doan1.catalog.dto.request.VersionRequest;
import com.doan1.catalog.dto.response.HistoryResponse;
import com.doan1.catalog.dto.response.PackageResponse;
import com.doan1.catalog.enums.PackageStatus;
import com.doan1.catalog.service.PackageQueryService;
import com.doan1.catalog.service.PackageWorkflowService;
import com.doan1.security.JwtPrincipalService;
import com.doan1.security.RequiresRole;
import com.doan1.security.Roles;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/packages")
@RequiresRole(Roles.ADMIN)
public class AdminPackageController {
  private final PackageWorkflowService workflow;
  private final PackageQueryService queries;
  private final JwtPrincipalService principals;

  public AdminPackageController(
      PackageWorkflowService workflow,
      PackageQueryService queries,
      JwtPrincipalService principals) {
    this.workflow = workflow;
    this.queries = queries;
    this.principals = principals;
  }

  @GetMapping
  public PageResponse<PackageResponse> list(
      HttpServletRequest request,
      @RequestParam(required = false) PackageStatus status,
      @RequestParam(required = false) String categoryId,
      @RequestParam(required = false) UUID providerId,
      @RequestParam(required = false) String q,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestParam(defaultValue = "createdAt") String sort,
      @RequestParam(defaultValue = "ASC") String direction) {
    return queries.adminPackages(status, categoryId, providerId, q, page, size, sort, direction);
  }

  @GetMapping("/pending-count")
  public long pendingCount() {
    return queries.pendingCount();
  }

  @GetMapping("/pending")
  public PageResponse<PackageResponse> pending(
      HttpServletRequest request,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestParam(defaultValue = "createdAt") String sort,
      @RequestParam(defaultValue = "ASC") String direction) {
    return queries.pendingPackages(page, size, sort, direction);
  }

  @GetMapping("/{id}")
  public PackageResponse get(HttpServletRequest request, @PathVariable UUID id) {
    return queries.adminPackage(id);
  }

  @PostMapping("/{id}/approve")
  public PackageResponse approve(
      HttpServletRequest request, @PathVariable UUID id, @Valid @RequestBody VersionRequest body) {
    var principal = principals.current(request);
    return workflow.approve(principal.accountId(), id, body.expectedVersion());
  }

  @PostMapping("/{id}/reject")
  public PackageResponse reject(
      HttpServletRequest request,
      @PathVariable UUID id,
      @RequestHeader("If-Match") long expectedVersion,
      @Valid @RequestBody RejectPackageRequest body) {
    var principal = principals.current(request);
    return workflow.reject(principal.accountId(), id, body.reason(), expectedVersion);
  }

  @GetMapping("/{id}/history")
  public List<HistoryResponse> history(HttpServletRequest request, @PathVariable UUID id) {
    return workflow.history(id);
  }

  @PostMapping("/{id}/deactivate")
  public PackageResponse deactivate(
      HttpServletRequest request, @PathVariable UUID id, @Valid @RequestBody VersionRequest body) {
    var principal = principals.current(request);
    return workflow.deactivate(principal.accountId(), id, body.expectedVersion());
  }
}
