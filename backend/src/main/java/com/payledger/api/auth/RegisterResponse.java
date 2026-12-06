package com.payledger.api.auth;

import java.util.UUID;

public record RegisterResponse(UUID userId, UUID accountId, String name, String email) {
}
