package com.doan1.catalog.service;

import com.doan1.catalog.dto.request.CategoryActiveRequest;
import com.doan1.catalog.dto.request.CreateCategoryRequest;
import com.doan1.catalog.dto.request.UpdateCategoryRequest;
import com.doan1.catalog.dto.response.CategoryHistoryResponse;
import com.doan1.catalog.dto.response.CategoryResponse;
import com.doan1.catalog.dto.response.InternalCategoryResponse;
import com.doan1.catalog.entity.Category;
import com.doan1.catalog.entity.CategoryHistory;
import com.doan1.catalog.repository.CategoryHistoryRepository;
import com.doan1.catalog.repository.CategoryRepository;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CategoryService {
  private final CategoryRepository categories;
  private final CategoryHistoryRepository history;
  private final Clock clock;

  public CategoryService(
      CategoryRepository categories, CategoryHistoryRepository history, Clock clock) {
    this.categories = categories;
    this.history = history;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public List<CategoryResponse> list() {
    return categories.findAllByActiveTrueOrderByDisplayOrderAscIdAsc().stream()
        .map(this::response)
        .toList();
  }

  @Transactional(readOnly = true)
  public CategoryResponse get(String id) {
    return categories
        .findById(id)
        .filter(Category::isActive)
        .map(this::response)
        .orElseThrow(
            () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found."));
  }

  @Transactional(readOnly = true)
  public List<CategoryResponse> adminList() {
    return categories.findAllByOrderByDisplayOrderAscIdAsc().stream().map(this::response).toList();
  }

  @Transactional
  public CategoryResponse create(CreateCategoryRequest input, UUID adminId) {
    if (categories.existsById(input.id())) {
      throw conflict("Category ID already exists.");
    }
    Category category =
        categories.saveAndFlush(
            new Category(
                input.id(),
                input.name().trim(),
                input.description().trim(),
                input.icon().trim(),
                input.displayOrder(),
                clock.instant()));
    record(category.getId(), adminId, "CREATED", null);
    return response(category);
  }

  @Transactional
  public CategoryResponse update(String id, UpdateCategoryRequest input, UUID adminId) {
    Category category = findCategory(id);
    category.update(
        input.name().trim(),
        input.description().trim(),
        input.icon().trim(),
        input.displayOrder(),
        clock.instant());
    categories.saveAndFlush(category);
    record(id, adminId, "UPDATED", null);
    return response(category);
  }

  @Transactional
  public CategoryResponse setActive(String id, CategoryActiveRequest input, UUID adminId) {
    Category category = findCategory(id);
    String reason = input.reason() == null ? null : input.reason().trim();
    if (!input.active() && (reason == null || reason.isBlank())) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "A reason is required to deactivate a category.");
    }
    if (category.isActive() != input.active()) {
      category.setActive(input.active(), clock.instant());
      categories.saveAndFlush(category);
      record(
          id,
          adminId,
          input.active() ? "ACTIVATED" : "DEACTIVATED",
          input.active() ? null : reason);
    }
    return response(category);
  }

  @Transactional(readOnly = true)
  public List<CategoryHistoryResponse> history(String id) {
    findCategory(id);
    return history.findAllByCategoryIdOrderByCreatedAtAsc(id).stream()
        .map(
            item ->
                new CategoryHistoryResponse(
                    item.getId(),
                    item.getCategoryId(),
                    item.getAdminId(),
                    item.getAction(),
                    item.getReason(),
                    item.getCreatedAt()))
        .toList();
  }

  @Transactional(readOnly = true)
  public InternalCategoryResponse internalGet(String id) {
    Category category = findCategory(id);
    return new InternalCategoryResponse(category.getId(), category.getName(), category.isActive());
  }

  private Category findCategory(String id) {
    return categories
        .findById(id)
        .orElseThrow(
            () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found."));
  }

  private void record(String categoryId, UUID adminId, String action, String reason) {
    history.save(new CategoryHistory(categoryId, adminId, action, reason, clock.instant()));
  }

  private CategoryResponse response(Category category) {
    return new CategoryResponse(
        category.getId(),
        category.getName(),
        category.getDescription(),
        category.getIcon(),
        category.getDisplayOrder(),
        category.isActive());
  }

  private ResponseStatusException conflict(String message) {
    return new ResponseStatusException(HttpStatus.CONFLICT, message);
  }
}
