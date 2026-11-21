package com.lirmo.multitenate.controlplane.tenant.domain.model;

import com.lirmo.multitenate.shared.crypto.SecretCipher;

import java.time.Instant;

public record StoredCredentials(String user, SecretCipher.Encrypted password, Instant createdAt, Instant rotatedAt) {
}
