package com.doan1.review;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@org.springframework.context.annotation.Import({
  com.doan1.api.GlobalCommonExceptionHandler.class,
  com.doan1.time.ClockConfiguration.class
})
public class ReviewServiceApplication {
  public static void main(String[] args) {
    SpringApplication.run(ReviewServiceApplication.class, args);
  }
}
