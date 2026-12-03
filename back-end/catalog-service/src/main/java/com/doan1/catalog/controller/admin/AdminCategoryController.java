package com.doan1.catalog.controller.admin;

import com.doan1.catalog.dto.request.CategoryActiveRequest;
import com.doan1.catalog.dto.request.CreateCategoryRequest;
import com.doan1.catalog.dto.request.UpdateCategoryRequest;
import com.doan1.catalog.dto.response.CategoryHistoryResponse;
import com.doan1.catalog.dto.response.CategoryResponse;
import com.doan1.catalog.service.CategoryService;
import com.doan1.security.JwtPrincipalService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/categories")
public class AdminCategoryController {
    private final CategoryService categories;
    private final JwtPrincipalService principals;

    public AdminCategoryController(CategoryService categories, JwtPrincipalService principals) {
        this.categories = categories;
        this.principals = principals;
    }

    @GetMapping
    public List<CategoryResponse> list(HttpServletRequest request) {
        principals.requireRole(request, "ADMIN");
        return categories.adminList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryResponse create(
            HttpServletRequest request, @Valid @RequestBody CreateCategoryRequest body) {
        var admin = principals.requireRole(request, "ADMIN");
        return categories.create(body, admin.accountId());
    }

    @PutMapping("/{id}")
    public CategoryResponse update(
            HttpServletRequest request,
            @PathVariable String id,
            @Valid @RequestBody UpdateCategoryRequest body) {
        var admin = principals.requireRole(request, "ADMIN");
        return categories.update(id, body, admin.accountId());
    }

    @PatchMapping("/{id}/active")
    public CategoryResponse setActive(
            HttpServletRequest request,
            @PathVariable String id,
            @Valid @RequestBody CategoryActiveRequest body) {
        var admin = principals.requireRole(request, "ADMIN");
        return categories.setActive(id, body, admin.accountId());
    }

    @GetMapping("/{id}/history")
    public List<CategoryHistoryResponse> history(HttpServletRequest request, @PathVariable String id) {
        principals.requireRole(request, "ADMIN");
        return categories.history(id);
    }
}
