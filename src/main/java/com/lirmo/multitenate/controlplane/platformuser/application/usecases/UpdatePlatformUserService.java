package com.lirmo.multitenate.controlplane.platformuser.application.usecases;

import java.time.Instant;

import org.springframework.stereotype.Service;

import com.lirmo.multitenate.controlplane.platformuser.application.usecases.support.PlatformUserLookupHelper;
import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.UpdatePlatformUserUseCase;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.command.UpdatePlatformUserCommand;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.out.PlatformUserRepository;
import com.lirmo.multitenate.controlplane.user.domain.exception.UserDomainException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class UpdatePlatformUserService implements UpdatePlatformUserUseCase {
    private final PlatformUserRepository userRepository;
    private final PlatformUserLookupHelper lookupHelper;

    @Override
    public PlatformUser updatePlatformUser(UpdatePlatformUserCommand command) {
        final PlatformUser existing = this.lookupHelper.requireActiveUser(command.userId());
        final String email = this.lookupHelper.normalize(command.email());

        if (!email.equals(existing.getEmail())
                && this.userRepository.existsByEmailAndDeletedFalse(email)) {
            throw UserDomainException.duplicateEmail(email);
        }

        final PlatformUser updated = existing.toBuilder()
                .email(email)
                .firstName(command.firstName())
                .lastName(command.lastName())
                .roles(command.roles())
                .updatedAt(Instant.now())
                .updatedBy(command.updatedBy())
                .build();

        updated.validate();

        final PlatformUser saved = this.userRepository.save(updated);
        log.info("User updated - userId: {}", saved.getId());
        return saved;
    }

}
