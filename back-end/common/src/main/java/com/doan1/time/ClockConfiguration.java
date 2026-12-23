package com.doan1.time;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Supplies the application {@link Clock}. Services import this configuration and inject the clock
 * wherever they need the current time, so tests can substitute a fixed or offset clock.
 */
@Configuration
public class ClockConfiguration {
  @Bean
  public Clock clock() {
    return Clock.systemUTC();
  }
}
