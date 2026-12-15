package com.doan1.profile.repository;

import com.doan1.profile.entity.ProfileOutboxEvent;
import com.doan1.profile.enums.ProfileOutboxStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProfileOutboxEventRepository extends JpaRepository<ProfileOutboxEvent, UUID> {
  List<ProfileOutboxEvent> findTop50ByStatusOrderByCreatedAtAsc(ProfileOutboxStatus status);
}
