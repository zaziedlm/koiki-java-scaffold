package com.example.equipment;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.security.authentication.password.CompromisedPasswordChecker;
import org.springframework.security.authentication.password.CompromisedPasswordDecision;

/** Offline fallback: rejects bundled well-known passwords, compared case-insensitively. */
final class OfflinePasswordDenyList implements CompromisedPasswordChecker {

    private static final String RESOURCE = "/password-deny-list.txt";

    private final Set<String> denied;

    OfflinePasswordDenyList(Set<String> denied) {
        this.denied = Set.copyOf(denied);
    }

    static OfflinePasswordDenyList load() {
        try (InputStream input = Objects.requireNonNull(
                        OfflinePasswordDenyList.class.getResourceAsStream(RESOURCE), RESOURCE);
                var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            return new OfflinePasswordDenyList(reader.lines()
                    .map(String::strip)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .map(line -> line.toLowerCase(Locale.ROOT))
                    .collect(Collectors.toSet()));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    @Override
    public CompromisedPasswordDecision check(@Nullable String password) {
        return new CompromisedPasswordDecision(
                password == null || denied.contains(password.toLowerCase(Locale.ROOT)));
    }
}
