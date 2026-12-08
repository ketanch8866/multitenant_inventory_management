package com.lirmo.multitenate.controlplane.tenant.infrastructure.sharding;

import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardEndpointPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Makes the {@code shards} table match {@link ShardRegistryProperties} at startup. Runners finish before the
 * application is ready, and the tenant schema migrator starts when it is ready; provisioning polls only after an
 * initial delay of seconds. So in practice nothing reads a shard address from before this ran.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ShardRegistryRunner implements ApplicationRunner {

  private final ShardRegistryProperties properties;
  private final ShardEndpointPort shardEndpoints;

  @Override
  public void run(final ApplicationArguments args) {
    if (!this.properties.enabled()) {
      return;
    }
    this.properties.shards().forEach(this::apply);
  }

  private void apply(final ShardRegistryProperties.Endpoint endpoint) {
    switch (this.shardEndpoints.repoint(endpoint.key(), endpoint.host(), endpoint.port())) {
      case CHANGED ->
          log.info("Shard [{}] now points at {}:{} (app.tenant.shard-registry)",
              endpoint.key(), endpoint.host(), endpoint.port());
      case UNCHANGED ->
          log.debug("Shard [{}] already points at {}:{}", endpoint.key(), endpoint.host(), endpoint.port());
      case UNKNOWN_SHARD ->
          log.warn("Shard [{}] is in app.tenant.shard-registry but not in the shards table, "
              + "so its address {}:{} was not applied", endpoint.key(), endpoint.host(), endpoint.port());
    }
  }
}
