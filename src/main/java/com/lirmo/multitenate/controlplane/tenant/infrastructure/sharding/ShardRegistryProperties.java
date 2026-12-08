package com.lirmo.multitenate.controlplane.tenant.infrastructure.sharding;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

/**
 * Where each shard server is, as seen from wherever this instance runs. The {@code shards} table holds one address
 * per shard, but the same server has different addresses depending on the caller: inside docker compose it is
 * {@code postgres-shard01:5432}, from the host (an IDE) it is {@code localhost:5433}. With {@code enabled}, startup makes
 * the table say what these settings say, so either way of starting the application works against the same databases.
 *
 * <p>Off by default. Production shards are registered deliberately, and a setting must not be able to repoint one.
 */
@ConfigurationProperties(prefix = "app.tenant.shard-registry")
public record ShardRegistryProperties(@DefaultValue("false") boolean enabled,
                                      List<Endpoint> shards) {

  private static final int MAX_PORT = 65_535;

  public ShardRegistryProperties {
    shards = shards == null ? List.of() : List.copyOf(shards);
  }

  /**
   * One shard's address. Checked when the settings are read, so a blank host (an empty environment variable, say)
   * stops the start with a message instead of surfacing later as a failed connection.
   */
  public record Endpoint(String key, String host, int port) {

    public Endpoint {
      if (key == null || key.isBlank()) {
        throw new IllegalArgumentException("app.tenant.shard-registry.shards: every shard needs a key");
      }
      if (host == null || host.isBlank()) {
        throw new IllegalArgumentException(
            "app.tenant.shard-registry.shards: shard '%s' needs a host (is its environment variable empty?)".formatted(key));
      }
      if (port < 1 || port > MAX_PORT) {
        throw new IllegalArgumentException(
            "app.tenant.shard-registry.shards: shard '%s' has port %d, expected 1 to %d".formatted(key, port, MAX_PORT));
      }
    }
  }
}
