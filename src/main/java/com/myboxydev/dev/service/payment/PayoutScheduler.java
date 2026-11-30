package com.myboxydev.dev.service.payment;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Roda o repasse de hora em hora. Desligado com {@code app.payouts.enabled=false} (testes). */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "app.payouts", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PayoutScheduler {
  private final PayoutService payoutService;

  public PayoutScheduler(PayoutService payoutService) {
    this.payoutService = payoutService;
  }

  @Scheduled(initialDelayString = "${app.payouts.initial-delay-ms:120000}", fixedDelayString = "${app.payouts.interval-ms:3600000}")
  public void run() {
    payoutService.runOnce();
  }
}
