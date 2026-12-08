//package com.lirmo.multitenate.controlplane.tenant.infrastructure.sharding;
//
//import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
//import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
//import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardRepository;
//import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardSelectionStrategy;
//import lombok.RequiredArgsConstructor;
//import org.springframework.stereotype.Component;
//
//@Component
//@RequiredArgsConstructor
//public class LeastLoadedShardSelectionStrategy implements ShardSelectionStrategy {
//
//  private final ShardRepository shardRepository;
//
//  @Override
//  public Shard selectShardForNewTenant() {
//    return this.shardRepository.findAllActiveOrderedByLoad().stream()
//        .filter(Shard::hasCapacity)
//        .findFirst()
//        .orElseThrow(TenantDomainException::noShardCapacityAvailable);
//  }
//}