package com.doan1.catalog.repository;

import com.doan1.catalog.entity.Category;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, String> {
  List<Category> findAllByActiveTrueOrderByDisplayOrderAscIdAsc();

  List<Category> findAllByOrderByDisplayOrderAscIdAsc();
}
