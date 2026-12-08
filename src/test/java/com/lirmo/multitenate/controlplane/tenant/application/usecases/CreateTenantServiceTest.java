package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.ShardCapacityReserver;
import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantRegistration;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ProvisioningStep;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ShardStatus;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantSlug;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantStatus;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.command.CreateTenantCommand;
import com.lirmo.multitenate.testsupport.FakeShardCapacity;
import com.lirmo.multitenate.testsupport.InMemoryShards;
import com.lirmo.multitenate.testsupport.InMemoryTenantTable;
import com.lirmo.multitenate.testsupport.MutableClock;
import com.lirmo.multitenate.testsupport.SequentialIds;
import com.lirmo.multitenate.testsupport.TenantObjects;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CreateTenantServiceTest {

  private static final String FIRST_KEY = "00000000000070008000000000000001";

  private final MutableClock clock = new MutableClock(Instant.parse("2026-11-20T10:00:00Z"));
  private final InMemoryTenantTable table = new InMemoryTenantTable();
  private final InMemoryShards shards = new InMemoryShards();
  private final FakeShardCapacity capacity = new FakeShardCapacity();
  private final CreateTenantService service = new CreateTenantService(
      this.table,
      new TenantRegistration(new ShardCapacityReserver(this.shards, this.capacity), this.table),
      new FakeEncoder(), new SequentialIds(), this.clock);

  CreateTenantServiceTest() {
    this.shards.add(Shard.builder().id("s1").host("db1").port(5433).status(ShardStatus.ACTIVE).build());
    this.capacity.setFree("s1", 10);
  }

  private static CreateTenantCommand command(final String name, final String code, final String email) {
    return new CreateTenantCommand(name, code, email, "Admin", "Admin@Acme.test", "Ada Admin", "Secr3t-passw0rd", "ops");
  }

  @Test
  void registersATenantThatIsWaitingForItsFirstStep() {
    final Tenant created = this.service.createTenant(command("Acme Trading", "acme", "acme@acme.test"));

    assertEquals("t1", created.getId());
    assertEquals(TenantStatus.PROVISIONING, created.getStatus());
    assertEquals(ProvisioningStep.CREATE_DATABASE, created.getProvisioningStep());
    assertEquals("s1", created.getShardId());
    assertEquals("acme-trading", created.getSlug().getValue());
    assertEquals("tenant_" + FIRST_KEY, created.getDbName().getValue());
  }

  @Test
  void theDatabaseNameComesFromAKeyNeverFromTheCompanyName() {
    final Tenant created = this.service.createTenant(command("Acme'; DROP DATABASE x; --", "acme", "acme@acme.test"));

    assertEquals("tenant_" + FIRST_KEY, created.getDbName().getValue());
  }

  @Test
  void onlyTheHashOfTheAdminPasswordIsKept() {
    final Tenant created = this.service.createTenant(command("Acme", "acme", "acme@acme.test"));

    assertEquals("hashed:Secr3t-passw0rd", created.getAdminPasswordHash());
    assertNotEquals("Secr3t-passw0rd", created.getAdminPasswordHash());
  }

  @Test
  void codesEmailsAndAdminNamesAreTrimmedAndLowercased() {
    final Tenant created = this.service.createTenant(command("Acme", " ACME ", " Acme@ACME.test "));

    assertEquals("acme", created.getCompanyCode());
    assertEquals("acme@acme.test", created.getEmail());
    assertEquals("admin", created.getAdminUsername());
    assertEquals("admin@acme.test", created.getAdminEmail());
  }

  @Test
  void aSlotIsTakenOnAShardAndTheTenantIsPlacedThere() {
    this.service.createTenant(command("Acme", "acme", "acme@acme.test"));

    assertEquals(9, this.capacity.free("s1"));
  }

  @Test
  void theTimeAndTheCreatorAreRecorded() {
    final Tenant created = this.service.createTenant(command("Acme", "acme", "acme@acme.test"));

    assertEquals(Instant.parse("2026-11-20T10:00:00Z"), created.getCreatedAt());
    assertEquals("ops", created.getCreatedBy());
  }

  @Test
  void aCompanyCodeThatIsTakenIsRefusedBeforeAnySlotIsTaken() {
    this.table.add(TenantObjects.provisioning("t0", "s1"));

    assertThrows(TenantDomainException.class, () -> this.service.createTenant(command("Other", "acme", "other@x.test")));

    assertEquals(List.of(), this.capacity.asked());
    assertEquals(1, this.table.size());
  }

  @Test
  void anEmailThatIsTakenIsRefusedBeforeAnySlotIsTaken() {
    this.table.add(TenantObjects.provisioning("t0", "s1"));

    assertThrows(TenantDomainException.class, () -> this.service.createTenant(command("Other", "other", "acme@acme.test")));

    assertEquals(List.of(), this.capacity.asked());
  }

  @Test
  void aNameInAnotherScriptStillGetsASlug() {
    final Tenant created = this.service.createTenant(command("ટેસ્ટ કંપની", "acme", "acme@acme.test"));

    assertEquals("tenant-00000000", created.getSlug().getValue());
  }

  @Test
  void aSlugThatIsAlreadyTakenGetsAShortSuffix() {
    this.table.add(TenantObjects.provisioning("t0", "s1").toBuilder()
        .slug(TenantSlug.ofRaw("acme-trading")).companyCode("old").email("old@x.test").build());

    final Tenant created = this.service.createTenant(command("Acme Trading", "acme", "acme@acme.test"));

    assertEquals("acme-trading-000000", created.getSlug().getValue());
  }

  @Test
  void aBlankCompanyNameIsRefusedAndNothingIsSaved() {
    assertThrows(TenantDomainException.class, () -> this.service.createTenant(command("   ", "acme", "acme@acme.test")));

    assertEquals(0, this.table.size());
  }

  @Test
  void whenNoShardHasRoomNothingIsSaved() {
    this.capacity.setFree("s1", 0);

    assertThrows(TenantDomainException.class, () -> this.service.createTenant(command("Acme", "acme", "acme@acme.test")));

    assertEquals(0, this.table.size());
  }

  private static final class FakeEncoder implements PasswordEncoder {

    @Override
    public String encode(final CharSequence rawPassword) {
      return "hashed:" + rawPassword;
    }

    @Override
    public boolean matches(final CharSequence rawPassword, final String encodedPassword) {
      return encode(rawPassword).equals(encodedPassword);
    }
  }
}
