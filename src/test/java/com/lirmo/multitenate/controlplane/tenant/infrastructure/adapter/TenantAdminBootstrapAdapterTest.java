package com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter;

import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;
import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.controlplane.user.domain.model.UserRole;
import com.lirmo.multitenate.controlplane.user.domain.port.out.UserRepository;
import com.lirmo.multitenate.shared.models.PageResult;
import com.lirmo.multitenate.testsupport.MutableClock;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TenantAdminBootstrapAdapterTest {

  private final MutableClock clock = new MutableClock(Instant.parse("2026-11-20T10:00:00Z"));
  private final FakeUsers users = new FakeUsers();
  private final TenantAdminBootstrapAdapter adapter = new TenantAdminBootstrapAdapter(this.users, this.clock);

  private void seed(final String tenantId, final String fullName) {
    this.adapter.bootstrapAdminUser(tenantId, DbName.ofRaw("tenant_x"), "admin", "admin@acme.test", fullName, "hash");
  }

  @Test
  void seedsTheCompanyAdminWithTheNameSplitInTwo() {
    seed("t1", "Ada Lovelace Admin");

    final User admin = this.users.saved.get(0);
    assertEquals("t1", admin.getTenantId());
    assertEquals("admin", admin.getUsername());
    assertEquals("Ada", admin.getFirstName());
    assertEquals("Lovelace Admin", admin.getLastName());
    assertEquals("hash", admin.getPassword());
    assertEquals(Set.of(UserRole.ROLE_COMPANY_ADMIN), admin.getRoles());
    assertEquals("system:tenant-provisioning", admin.getCreatedBy());
    assertEquals(Instant.parse("2026-11-20T10:00:00Z"), admin.getCreatedAt());
  }

  @Test
  void aSingleNameLeavesTheLastNameEmpty() {
    seed("t1", "Madonna");

    assertEquals("Madonna", this.users.saved.get(0).getFirstName());
    assertEquals("", this.users.saved.get(0).getLastName());
  }

  @Test
  void runningTheStepAgainSeedsNothingMore() {
    seed("t1", "Ada Admin");
    seed("t1", "Ada Admin");

    assertEquals(1, this.users.saved.size());
  }

  @Test
  void theSameUsernameInAnotherTenantIsAnotherUser() {
    seed("t1", "Ada Admin");
    seed("t2", "Ada Admin");

    assertEquals(2, this.users.saved.size());
  }

  private static final class FakeUsers implements UserRepository {

    private final List<User> saved = new ArrayList<>();

    @Override
    public User save(final User user) {
      final User stored = user.toBuilder().id("u" + (this.saved.size() + 1)).build();
      this.saved.add(stored);
      return stored;
    }

    @Override
    public boolean existsByTenantIdAndUsernameAndDeletedFalse(final String tenantId, final String username) {
      return this.saved.stream().anyMatch(u -> u.getTenantId().equals(tenantId) && u.getUsername().equals(username));
    }

    @Override
    public Optional<User> findByTenantIdAndId(final String tenantId, final String userId) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Optional<User> findByTenantIdAndUsername(final String tenantId, final String username) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Optional<User> findByTenantIdAndEmail(final String tenantId, final String email) {
      throw new UnsupportedOperationException();
    }

    @Override
    public boolean existsByTenantIdAndEmailAndDeletedFalse(final String tenantId, final String email) {
      throw new UnsupportedOperationException();
    }

    @Override
    public PageResult<User> findAllByTenantId(final String tenantId, final int page, final int size) {
      throw new UnsupportedOperationException();
    }
  }
}
