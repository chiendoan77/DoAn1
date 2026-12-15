package com.doan1.profile.repository;

import com.doan1.profile.entity.CustomerProfile;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerProfileRepository extends JpaRepository<CustomerProfile, UUID> {}
