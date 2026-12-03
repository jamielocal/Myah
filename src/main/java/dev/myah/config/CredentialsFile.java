package dev.myah.config;

import java.util.LinkedHashMap;
import java.util.Map;

final class CredentialsFile {
    public final Map<String, CredentialRecord> providers = new LinkedHashMap<String, CredentialRecord>();
}

