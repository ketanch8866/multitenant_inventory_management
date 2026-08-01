package com.lirmo.multitenate.dataplane.product.infrastructure.converter;

import com.lirmo.multitenate.dataplane.product.domain.model.Money;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.math.BigDecimal;

@Converter(autoApply = true)
public class MoneyConverter implements AttributeConverter<Money, BigDecimal> {

  @Override
  public BigDecimal convertToDatabaseColumn(final Money money) {
    return money == null ? null : money.getValue();
  }

  @Override
  public Money convertToEntityAttribute(final BigDecimal value) {
    return value == null ? null : Money.of(value);
  }
}
