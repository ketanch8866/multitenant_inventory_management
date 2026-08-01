package com.lirmo.multitenate.controlplane.tenant.infrastructure.entity.converters;

import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class DbNameConverter implements AttributeConverter<DbName, String> {

    @Override
    public String convertToDatabaseColumn(DbName dbName) {
        return dbName != null ? dbName.getValue() : null;
    }

    @Override
    public DbName convertToEntityAttribute(String dbName) {
        return dbName != null ? DbName.ofRaw(dbName) : null;
    }

}
