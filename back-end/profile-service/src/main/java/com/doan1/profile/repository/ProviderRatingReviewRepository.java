package com.doan1.profile.repository;

import com.doan1.profile.entity.ProviderRatingReview;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProviderRatingReviewRepository extends JpaRepository<ProviderRatingReview, UUID> {}
