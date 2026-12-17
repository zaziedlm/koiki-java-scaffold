package com.example.equipment;

import static org.springframework.security.config.Customizer.withDefaults;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Application-owned browser security chain.
 *
 * <p>The chain lists its routes explicitly and runs before the KOIKI fallback, which denies every
 * request that no application chain matches. CSRF and the standard security headers stay enabled.
 * URL rules are a first gate only: every Use Case also checks its permission with
 * {@code @PreAuthorize}.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class WebSecurityConfiguration {

    @Bean
    @Order(0)
    SecurityFilterChain browserSecurityFilterChain(
            HttpSecurity http, Customizer<HttpSecurity> koikiSessionLogoutCustomizer) throws Exception {
        http.securityMatcher("/", "/login", "/logout", "/error", "/koiki-web/**", "/webjars/**",
                "/css/**", "/lending/**", "/assets/**", "/members/**");
        http.authorizeHttpRequests(requests -> requests
                .requestMatchers("/login", "/error", "/koiki-web/**", "/webjars/**", "/css/**").permitAll()
                .requestMatchers("/members/**").hasAuthority(Permissions.MEMBER_ADMIN)
                .requestMatchers("/assets/**").hasAuthority(Permissions.EQUIPMENT_MANAGE)
                .requestMatchers("/lending/manage/**").hasAuthority(Permissions.LENDING_PROCESS)
                .requestMatchers("/lending/**")
                        .hasAnyAuthority(Permissions.LENDING_REQUEST, Permissions.LENDING_PROCESS)
                .anyRequest().authenticated());
        http.formLogin(form -> form.loginPage("/login").defaultSuccessUrl("/", true));
        http.csrf(withDefaults());
        http.headers(withDefaults());
        koikiSessionLogoutCustomizer.customize(http);
        return http.build();
    }
}
