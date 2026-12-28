package com.doan1.review.controller;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.doan1.review.entity.Review;
import com.doan1.review.repository.ReviewRepository;
import com.doan1.security.JwtPrincipalService;
import com.doan1.security.test.JwtTestKeys;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(InternalReviewController.class)
@org.springframework.context.annotation.Import(com.doan1.review.service.ReviewVisibilityQuery.class)
class InternalReviewControllerTests {
  private static final String SERVICE_KEY = "profile-review-internal-key-1234567890";
  private static final String PATH = "/internal/reviews/provider-visibility";

  @Autowired private MockMvc mockMvc;
  @MockitoBean private ReviewRepository reviews;
  @MockitoBean private JwtPrincipalService jwtPrincipalService;

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    JwtTestKeys.registerPublicKey(registry);
    registry.add("service.api-keys.profile", () -> SERVICE_KEY);
  }

  @Test
  void rejectsMissingOrWrongServiceKey() throws Exception {
    mockMvc.perform(get(PATH)).andExpect(status().isUnauthorized());
    mockMvc
        .perform(get(PATH).header("X-Service-Api-Key", "wrong-key-that-is-long-enough-123456"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void returnsProviderReviewVisibilityWithoutReviewerFields() throws Exception {
    UUID targetId = UUID.randomUUID();
    Review visible =
        new Review(
            null,
            UUID.randomUUID(),
            UUID.randomUUID(),
            "CUSTOMER",
            targetId,
            "PROVIDER",
            5,
            "Rất tốt",
            java.time.Instant.now());
    Review hidden =
        new Review(
            null,
            UUID.randomUUID(),
            UUID.randomUUID(),
            "CUSTOMER",
            targetId,
            "PROVIDER",
            2,
            "Nội dung bị ẩn",
            java.time.Instant.now());
    hidden.setHidden(true, "spam", java.time.Instant.now());
    when(reviews.findByTargetRoleOrderByIdAsc(eq("PROVIDER"), any()))
        .thenReturn(new PageImpl<>(List.of(visible, hidden)));

    mockMvc
        .perform(get(PATH).header("X-Service-Api-Key", SERVICE_KEY))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()", is(2)))
        .andExpect(jsonPath("$.content[0].reviewId").value(visible.getId().toString()))
        .andExpect(jsonPath("$.content[0].targetId").value(targetId.toString()))
        .andExpect(jsonPath("$.content[0].rating", is(5)))
        .andExpect(jsonPath("$.content[0].hidden", is(false)))
        .andExpect(jsonPath("$.content[1].hidden", is(true)))
        .andExpect(jsonPath("$.content[0].reviewerAccountId").doesNotExist())
        .andExpect(jsonPath("$.content[0].comment").doesNotExist());
  }
}
