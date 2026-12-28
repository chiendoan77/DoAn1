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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

class GlobalCommonExceptionHandlerTests {

  @RestController
  static class TestController {
    @GetMapping("/business/{code}")
    void rejected(@PathVariable ErrorCode code) {
      throw new BusinessException(code, "reason");
    }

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

    @GetMapping("/test/required")
    String required(@RequestParam("q") String q) {
      return q;
    }

    @GetMapping("/test/page")
    String page(@RequestParam("page") int page) {
      return String.valueOf(page);
    }

    @PostMapping("/test/upload")
    String upload() {
      throw new MaxUploadSizeExceededException(1024);
    }

    @GetMapping("/test/status/{code}")
    String status(@PathVariable("code") int code) {
      HttpStatus status =
          switch (code) {
            case 401 -> HttpStatus.UNAUTHORIZED;
            case 403 -> HttpStatus.FORBIDDEN;
            case 404 -> HttpStatus.NOT_FOUND;
            default -> HttpStatus.CONFLICT;
          };
      throw new ResponseStatusException(status, "status-" + code);
    }

    @GetMapping("/test/notacceptable")
    String notAcceptable() throws HttpMediaTypeNotAcceptableException {
      throw new HttpMediaTypeNotAcceptableException(java.util.List.of(MediaType.APPLICATION_JSON));
    }
  }

  record TestBody(@NotNull(message = "Giá trị không được null") String name) {}

  private MockMvc mockMvc;

  @org.junit.jupiter.params.ParameterizedTest
  @org.junit.jupiter.params.provider.CsvSource({
    "VALIDATION_FAILED,400", "UNAUTHORIZED,401", "FORBIDDEN,403", "EMAIL_NOT_VERIFIED,403",
    "NOT_FOUND,404", "INVALID_STATE,409", "CONFLICT,409", "BOOKING_QUOTA_EXCEEDED,409",
    "ACCOUNT_LOCKED,429", "RATE_LIMITED,429", "INTERNAL_ERROR,500"
  })
  void mapsBusinessErrorsWithoutChangingPublicCodes(String code, int expected) throws Exception {
    mockMvc
        .perform(get("/business/" + code))
        .andExpect(status().is(expected))
        .andExpect(jsonPath("$.code").value(code))
        .andExpect(jsonPath("$.detail").value("reason"));
  }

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

  @Test
  void internalSpringExceptionMessageIsNotExposed() {
    GlobalCommonExceptionHandler handler = new GlobalCommonExceptionHandler();
    java.lang.reflect.Method method;
    try {
      method =
          GlobalCommonExceptionHandler.class.getDeclaredMethod(
              "handleExceptionInternal",
              Exception.class,
              Object.class,
              org.springframework.http.HttpHeaders.class,
              org.springframework.http.HttpStatusCode.class,
              org.springframework.web.context.request.WebRequest.class);
      method.setAccessible(true);
      org.springframework.http.ResponseEntity<?> response =
          (org.springframework.http.ResponseEntity<?>)
              method.invoke(
                  handler,
                  new IllegalStateException("spring-secret internal"),
                  null,
                  new org.springframework.http.HttpHeaders(),
                  HttpStatus.BAD_REQUEST,
                  null);
      org.springframework.http.ProblemDetail detail =
          (org.springframework.http.ProblemDetail) response.getBody();
      org.junit.jupiter.api.Assertions.assertEquals("Yêu cầu không hợp lệ.", detail.getDetail());
      org.junit.jupiter.api.Assertions.assertFalse(detail.getDetail().contains("spring-secret"));
    } catch (Exception exception) {
      throw new RuntimeException(exception);
    }
  }

  @Test
  void handlesMalformedJsonAsValidationFailure() throws Exception {
    mockMvc
        .perform(post("/test/valid").contentType("application/json").content("{"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @Test
  void handlesMethodNotAllowedWithSupportedMethodsInAllowHeader() throws Exception {
    mockMvc
        .perform(post("/test/success"))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                .exists("Allow"));
  }

  @Test
  void handlesUnsupportedMediaType() throws Exception {
    mockMvc
        .perform(post("/test/valid").contentType("text/plain").content("{\"name\":\"ok\"}"))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
  }

  @Test
  void handlesMissingRequiredParameter() throws Exception {
    mockMvc
        .perform(get("/test/required"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @Test
  void handlesParameterTypeMismatch() throws Exception {
    mockMvc
        .perform(get("/test/page").param("page", "abc"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @Test
  void handlesUploadTooLarge() throws Exception {
    mockMvc
        .perform(post("/test/upload").content("{}").contentType("application/json"))
        .andExpect(status().isPayloadTooLarge())
        .andExpect(jsonPath("$.code").value("PAYLOAD_TOO_LARGE"));
  }

  @Test
  void handlesNotAcceptable() throws Exception {
    mockMvc
        .perform(get("/test/notacceptable").accept("application/xml"))
        .andExpect(status().isNotAcceptable())
        .andExpect(jsonPath("$.code").value("NOT_ACCEPTABLE"));
  }

  @Test
  void keepsResponseStatusContracts() throws Exception {
    mockMvc
        .perform(get("/test/status/401"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.detail").value("status-401"))
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    mockMvc
        .perform(get("/test/status/403"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.detail").value("status-403"))
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    mockMvc
        .perform(get("/test/status/404"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.detail").value("status-404"))
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    mockMvc
        .perform(get("/test/status/409"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.detail").value("status-409"))
        .andExpect(jsonPath("$.code").value("CONFLICT"));
  }
}
