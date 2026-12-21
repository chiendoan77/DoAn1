package com.doan1.catalog.event;

import com.doan1.catalog.entity.ProviderSuspension;
import com.doan1.catalog.repository.ProviderSuspensionRepository;
import com.doan1.events.ProviderSuspensionChangedEvent;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ProviderSuspensionConsumer {
  private final ProviderSuspensionRepository suspensions;

  public ProviderSuspensionConsumer(ProviderSuspensionRepository suspensions) {
    this.suspensions = suspensions;
  }

  @RabbitListener(queues = "catalog.provider-suspension")
  @Transactional
  public void receive(ProviderSuspensionChangedEvent event) {
    ProviderSuspension current = suspensions.findById(event.providerId()).orElse(null);
    if (current == null) {
      suspensions.save(
          new ProviderSuspension(event.providerId(), event.suspended(), event.occurredAt()));
      return;
    }
    // Ignore an older event that arrives after a newer one for the same provider.
    if (current.getUpdatedAt().isAfter(event.occurredAt())) {
      return;
    }
    current.change(event.suspended(), event.occurredAt());
    suspensions.save(current);
  }
}
