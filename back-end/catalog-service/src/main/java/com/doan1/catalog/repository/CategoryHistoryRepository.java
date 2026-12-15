package com.doan1.catalog.repository;

import com.doan1.catalog.entity.CategoryHistory;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryHistoryRepository extends JpaRepository<CategoryHistory, UUID> {
  List<CategoryHistory> findAllByCategoryIdOrderByCreatedAtAsc(String categoryId);
}
