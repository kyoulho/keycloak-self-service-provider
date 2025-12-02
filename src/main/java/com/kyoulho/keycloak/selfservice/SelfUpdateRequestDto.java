package com.kyoulho.keycloak.selfservice;

public record SelfUpdateRequestDto(
        String email,
        String firstName,
        String lastName,
        java.util.Map<String, java.util.List<String>> attributes
) {}
