package com.doan1.profile;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;
import com.doan1.profile.config.ProfileImageProperties;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(ProfileImageProperties.class)
public class ProfileServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(ProfileServiceApplication.class, args);
    }
}
