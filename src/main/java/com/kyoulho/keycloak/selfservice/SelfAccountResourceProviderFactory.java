package com.kyoulho.keycloak.selfservice;

import org.keycloak.Config;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.services.resource.RealmResourceProvider;
import org.keycloak.services.resource.RealmResourceProviderFactory;

public class SelfAccountResourceProviderFactory implements RealmResourceProviderFactory {
    public static final String ID = "self-account";

    private java.util.Set<String> allowedAttributes = new java.util.HashSet<>();
    private boolean reauthRequired = true;

    @Override
    public RealmResourceProvider create(KeycloakSession session) {
        return new SelfAccountResourceProvider(session, allowedAttributes, reauthRequired);
    }

    @Override
    public void init(Config.Scope config) {
        String attrs = config.get("allowed_attributes");
        if (attrs != null && !attrs.isBlank()) {
            for (String s : attrs.split(",")) {
                allowedAttributes.add(s.trim());
            }
        }
        
        reauthRequired = config.getBoolean("reauth_required", true);
    }

    @Override
    public void postInit(KeycloakSessionFactory factory) {
    }

    @Override
    public void close() {
    }

    @Override
    public String getId() {
        return ID;
    }
}
