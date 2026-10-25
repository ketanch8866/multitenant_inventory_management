package com.lirmo.multitenate.controlplane.tenant.domain.model;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.Objects;


@Getter
@Builder(toBuilder = true)
public final class Shard {

  private final String id;
  private final Instant createdAt;
  private final String createdBy;
  private final Instant updatedAt;
  private final String updatedBy;
  private final Boolean deleted;
  private final Long version;

  private final String shardKey;
  private final String host;
  private final int port;
  private final ShardStatus status;
  private final int maxTenants;
  private final int currentTenantCount;

  public void validate() {
    Objects.requireNonNull(shardKey, "shardKey required");
    Objects.requireNonNull(host, "host required");
    Objects.requireNonNull(status, "status required");
    if (this.port <= 0) {
      throw TenantDomainException.invalidShardConfiguration(
          "port must be positive, got: " + this.port);
    }
  }

  public boolean hasCapacity() {
    return this.status == ShardStatus.ACTIVE && this.currentTenantCount < this.maxTenants;
  }

  public Shard incrementTenantCount() {
    return toBuilder().currentTenantCount(this.currentTenantCount + 1).build();
  }
}
