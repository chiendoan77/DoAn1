package com.doan1.profile;

import com.doan1.api.GlobalCommonExceptionHandler;
import com.doan1.profile.config.ProfileImageProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(ProfileImageProperties.class)
@Import({GlobalCommonExceptionHandler.class, com.doan1.time.ClockConfiguration.class})
public class ProfileServiceApplication {
  public static void main(String[] args) {
    SpringApplication.run(ProfileServiceApplication.class, args);
  }
}
