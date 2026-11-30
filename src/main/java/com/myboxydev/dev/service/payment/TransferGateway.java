package com.myboxydev.dev.service.payment;

/** Transferência da conta da plataforma para a conta conectada do vendedor. Valores em centavos. */
public interface TransferGateway {

  /**
   * @param sourceTransaction cobrança que originou o dinheiro ({@code ch_}/{@code py_}); a transferência
   *                          fica disponível quando ela liquidar
   * @return id da transferência ({@code tr_...})
   */
  String transfer(long amountCents, String destinationAccount, String transferGroup,
                  String sourceTransaction, String orderNumber, String idempotencyKey);
}
