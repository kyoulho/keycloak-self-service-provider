package com.kyoulho.keycloak.selfservice;

import org.keycloak.models.KeycloakSession;
import org.keycloak.services.resource.RealmResourceProvider;

public class SelfAccountResourceProvider implements RealmResourceProvider {
    private final KeycloakSession session;
    private final java.util.Set<String> allowedAttributes;
    private final boolean reauthRequired;

    public SelfAccountResourceProvider(KeycloakSession session, java.util.Set<String> allowedAttributes, boolean reauthRequired) {
        this.session = session;
        this.allowedAttributes = allowedAttributes;
        this.reauthRequired = reauthRequired;
    }

    @Override
    public Object getResource() {
        return new SelfAccountResource(session, allowedAttributes, reauthRequired);
    }

    @Override
    public void close() {
    }
}
