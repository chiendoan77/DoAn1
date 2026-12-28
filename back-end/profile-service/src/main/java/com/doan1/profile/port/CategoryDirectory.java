package com.doan1.profile.port;

public interface CategoryDirectory {
  CategoryDetails requireActiveCategory(String categoryId);

  record CategoryDetails(String id, String name, boolean active) {}
}
