package com.myboxydev.dev.service.payment;

import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.net.RequestOptions;
import com.stripe.param.TransferCreateParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Repasse ao vendedor (cobranças e transferências separadas). */
@Component
public class StripeTransferClient implements TransferGateway {

  private static final Logger log = LoggerFactory.getLogger(StripeTransferClient.class);
  private final String secretKey;

  public StripeTransferClient(@Value("${app.integrations.stripe.secret-key}") String secretKey) {
    this.secretKey = secretKey == null ? "" : secretKey.trim();
  }

  @Override
  public String transfer(long amountCents, String destinationAccount, String transferGroup,
                         String sourceTransaction, String orderNumber, String idempotencyKey) {
    if (secretKey.isBlank()) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Integração Stripe não configurada");
    }
    TransferCreateParams.Builder params = TransferCreateParams.builder()
            .setAmount(amountCents)
            .setCurrency("brl")
            .setDestination(destinationAccount)
            .setTransferGroup(transferGroup)
            .putMetadata("order_number", orderNumber);
    if (sourceTransaction != null && !sourceTransaction.isBlank()) params.setSourceTransaction(sourceTransaction);
    try {
      return new StripeClient(secretKey).transfers()
              .create(params.build(), RequestOptions.builder().setIdempotencyKey(idempotencyKey).build())
              .getId();
    } catch (StripeException exception) {
      log.warn("[Payout] falha na transferência do pedido {}: {} ({})", orderNumber, exception.getCode(), exception.getRequestId());
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Não foi possível transferir ao vendedor", exception);
    }
  }
}
