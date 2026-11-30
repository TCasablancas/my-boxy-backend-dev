package com.myboxydev.dev.domain.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;

/** Evento de webhook da Stripe já processado (a Stripe pode reenviar o mesmo evento). */
@Entity
@Table(name = "stripe_events", schema = "public")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class StripeEventEntity {
  @Id
  @Column(name = "id", nullable = false, length = 255)
  private String id;

  @Column(name = "type", nullable = false, length = 100)
  private String type;

  @CreationTimestamp
  @Column(name = "received_at", nullable = false, updatable = false)
  private OffsetDateTime receivedAt;

  public StripeEventEntity(String id, String type) {
    this.id = id;
    this.type = type;
  }
}
