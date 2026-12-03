package com.doan1.catalog.repository;

import com.doan1.catalog.entity.CategoryHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CategoryHistoryRepository extends JpaRepository<CategoryHistory, UUID> {
    List<CategoryHistory> findAllByCategoryIdOrderByCreatedAtAsc(String categoryId);
}
