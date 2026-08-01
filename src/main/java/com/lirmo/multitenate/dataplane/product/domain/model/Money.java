package com.lirmo.multitenate.dataplane.product.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;


public final class Money implements Comparable<Money> {

  private static final int SCALE = 2;

  private final BigDecimal amount;

  private Money(final BigDecimal amount) {
    this.amount = amount;
  }

  public static Money of(final BigDecimal amount) {
    Objects.requireNonNull(amount, "amount must not be null");
    if (amount.compareTo(BigDecimal.ZERO) < 0) {
      throw new IllegalArgumentException("Money amount cannot be negative: " + amount);
    }
    return new Money(amount.setScale(SCALE, RoundingMode.HALF_UP));
  }

  public static Money zero() {
    return new Money(BigDecimal.ZERO.setScale(SCALE));
  }

  public BigDecimal getValue() {
    return this.amount;
  }

  @Override
  public int compareTo(final Money other) {
    return this.amount.compareTo(other.amount);
  }

  @Override
  public boolean equals(final Object o) {
    return o instanceof Money m && this.amount.compareTo(m.amount) == 0;
  }

  @Override
  public int hashCode() {
    return this.amount.stripTrailingZeros().hashCode();
  }

  @Override
  public String toString() {
    return this.amount.toPlainString();
  }
}
