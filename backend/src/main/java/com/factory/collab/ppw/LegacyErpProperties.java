package com.factory.collab.ppw;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Read-only connection to the old ERP. Off by default. */
@ConfigurationProperties("collab.legacy-erp")
public record LegacyErpProperties(boolean enabled, String url, String username, String password, int sinceDays) {
    @Override
    public String toString() {
        return "LegacyErpProperties[enabled=" + enabled + "]"; // never print credentials
    }
}
