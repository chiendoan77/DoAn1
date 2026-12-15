package com.doan1.booking.config;

import com.doan1.outbox.RabbitEventsConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

@Configuration
@Import(RabbitEventsConfiguration.class)
public class RabbitConfiguration {
}
