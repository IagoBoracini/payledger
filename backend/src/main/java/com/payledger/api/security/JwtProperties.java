package com.payledger.api.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "payledger.jwt")
public record JwtProperties(String secret, String issuer, long expirationMinutes) {
}
