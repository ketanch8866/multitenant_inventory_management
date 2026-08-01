package com.lirmo.multitenate.controlplane.tenant.infrastructure.entity.converters;

import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantSlug;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class TenantSlugConverter implements AttributeConverter<TenantSlug, String> {

  @Override
  public String convertToDatabaseColumn(TenantSlug tenantSlug) {
    return tenantSlug != null ? tenantSlug.getValue() : null;

  }

  @Override
  public TenantSlug convertToEntityAttribute(String tenantSlug) {
    return tenantSlug != null ? TenantSlug.ofRaw(tenantSlug) : null;
  }
}
