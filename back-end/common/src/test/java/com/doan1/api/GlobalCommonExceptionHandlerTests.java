package com.doan1.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

class GlobalCommonExceptionHandlerTests {

  @RestController
  static class TestController {
    @GetMapping("/test/success")
    String success() {
      return "OK";
    }

    @PostMapping("/test/valid")
    String valid(@Valid @RequestBody TestBody body) {
      return "OK";
    }

    @GetMapping("/test/status")
    String statusExc() {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Conflict occurred");
    }

    @GetMapping("/test/generic")
    String genericExc() {
      throw new RuntimeException("Unexpected DB error");
    }

    @GetMapping("/test/notfound")
    String notFoundExc() throws Exception {
      throw new NoResourceFoundException(HttpMethod.GET, "/test/missing");
    }
  }

  record TestBody(@NotNull(message = "Giá trị không được null") String name) {}

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
    validator.afterPropertiesSet();
    mockMvc =
        standaloneSetup(new TestController())
            .setControllerAdvice(new GlobalCommonExceptionHandler())
            .setValidator(validator)
            .build();
  }

  @Test
  void handlesResponseStatusException() throws Exception {
    mockMvc
        .perform(get("/test/status"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONFLICT"))
        .andExpect(jsonPath("$.detail").value("Conflict occurred"));
  }

  @Test
  void handlesNoResourceFoundException() throws Exception {
    mockMvc
        .perform(get("/test/notfound"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"))
        .andExpect(jsonPath("$.detail").value("Không tìm thấy tài nguyên."));
  }

  @Test
  void handlesValidationException() throws Exception {
    mockMvc
        .perform(post("/test/valid").contentType("application/json").content("{\"name\":null}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.detail").value("Vui lòng kiểm tra lại thông tin đã nhập."))
        .andExpect(jsonPath("$.errors.name").exists());
  }

  @Test
  void handlesGenericException() throws Exception {
    mockMvc
        .perform(get("/test/generic"))
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
        .andExpect(jsonPath("$.detail").value("Đã xảy ra lỗi nội bộ hệ thống."));
  }
}
