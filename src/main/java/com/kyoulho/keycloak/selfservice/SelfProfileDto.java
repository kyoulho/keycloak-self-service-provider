package com.kyoulho.keycloak.selfservice;

public record SelfProfileDto(
        String id,
        String username,
        String email,
        String firstName,
        String lastName,
        java.util.Map<String, java.util.List<String>> attributes
) {}
