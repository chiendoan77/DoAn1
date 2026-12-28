package com.doan1.review.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.doan1.review.repository.ReviewRepository;
import com.doan1.security.JwtPrincipalService;
import com.doan1.security.test.JwtTestKeys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(InternalReviewController.class)
@org.springframework.context.annotation.Import(com.doan1.review.service.ReviewVisibilityQuery.class)
class InternalReviewControllerUnconfiguredKeyTests {
  private static final String PATH = "/internal/reviews/provider-visibility";

  @Autowired private MockMvc mockMvc;
  @MockitoBean private ReviewRepository reviews;
  @MockitoBean private JwtPrincipalService jwtPrincipalService;

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    JwtTestKeys.registerPublicKey(registry);
    registry.add("service.api-keys.profile", () -> "");
  }

  @Test
  void returnsServiceUnavailableWhenInternalKeyIsNotConfigured() throws Exception {
    mockMvc
        .perform(get(PATH).header("X-Service-Api-Key", "any-supplied-key-1234567890abcdef"))
        .andExpect(status().isServiceUnavailable());
    mockMvc.perform(get(PATH)).andExpect(status().isServiceUnavailable());
    verifyNoInteractions(reviews);
  }
}
