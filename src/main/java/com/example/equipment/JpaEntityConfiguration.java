package com.example.equipment;

import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Configuration;

/**
 * Scans the application's own JPA entities. The KOIKI starters declare {@code @EntityScan} for
 * their entities, which replaces Boot's default scan, so the application declares its own.
 */
@Configuration(proxyBeanMethods = false)
@EntityScan(basePackageClasses = EquipmentLendingApplication.class)
class JpaEntityConfiguration {
}
