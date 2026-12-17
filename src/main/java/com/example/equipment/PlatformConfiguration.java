package com.example.equipment;

import java.time.Clock;
import java.time.ZoneId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.password.CompromisedPasswordChecker;
import org.springframework.security.web.authentication.password.HaveIBeenPwnedRestApiPasswordChecker;

/**
 * Application-wide beans that the Framework leaves to the application.
 *
 * <p>The Framework enables {@code IdentityAdministration} only when the application provides a
 * {@link CompromisedPasswordChecker}. The default asks Have I Been Pwned with k-anonymity (only
 * the first five characters of the SHA-1 hash leave the process). {@code offline} is for networks
 * that cannot reach the service and checks a short bundled deny list only.
 */
@Configuration(proxyBeanMethods = false)
class PlatformConfiguration {

    private static final Logger logger = LoggerFactory.getLogger(PlatformConfiguration.class);

    /** Business dates ("today", overdue) follow this zone; instants stay absolute. */
    @Bean
    Clock clock(@Value("${equipment.business-time-zone:Asia/Tokyo}") ZoneId zone) {
        return Clock.system(zone);
    }

    @Bean
    CompromisedPasswordChecker compromisedPasswordChecker(
            @Value("${equipment.password-check.mode:haveibeenpwned}") String mode) {
        return switch (mode) {
            case "haveibeenpwned" -> new HaveIBeenPwnedRestApiPasswordChecker();
            case "offline" -> {
                logger.warn("Password breach check runs offline against a short bundled deny list only. "
                        + "Use equipment.password-check.mode=haveibeenpwned where the network allows it.");
                yield OfflinePasswordDenyList.load();
            }
            default -> throw new IllegalStateException(
                    "equipment.password-check.mode must be haveibeenpwned or offline.");
        };
    }
}
