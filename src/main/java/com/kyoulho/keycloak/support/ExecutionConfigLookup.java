package com.kyoulho.keycloak.support;

import org.keycloak.models.AuthenticationExecutionModel;
import org.keycloak.models.AuthenticationFlowModel;
import org.keycloak.models.AuthenticatorConfigModel;
import org.keycloak.models.RealmModel;

import java.util.Map;
import java.util.Objects;

public final class ExecutionConfigLookup {
    private ExecutionConfigLookup() {}

    public static Map<String, String> findConfig(RealmModel realm, String providerId) {
        if (realm == null || providerId == null) return Map.of();

        return realm.getAuthenticationFlowsStream()
                .map(flow -> findConfigInFlowRecursively(realm, flow, providerId))
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(Map.of());
    }

    private static Map<String, String> findConfigInFlowRecursively(RealmModel realm,
                                                                   AuthenticationFlowModel flow,
                                                                   String providerId) {
        if (flow == null) return null;

        for (AuthenticationExecutionModel exe : (Iterable<AuthenticationExecutionModel>)
                realm.getAuthenticationExecutionsStream(flow.getId())::iterator) {

            if (exe.isAuthenticatorFlow()) {
                AuthenticationFlowModel sub = realm.getAuthenticationFlowById(exe.getFlowId());
                Map<String, String> found = findConfigInFlowRecursively(realm, sub, providerId);
                if (found != null) return found;
                continue;
            }

            if (providerId.equals(exe.getAuthenticator())) {
                String cfgId = exe.getAuthenticatorConfig();
                if (cfgId == null) return Map.of();
                AuthenticatorConfigModel cfg = realm.getAuthenticatorConfigById(cfgId);
                if (cfg == null || cfg.getConfig() == null) return Map.of();
                return cfg.getConfig();
            }
        }
        return null;
    }
}
