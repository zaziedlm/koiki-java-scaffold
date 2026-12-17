package com.example.equipment;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.koikifw.audit.BusinessAuditRecorder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Shared setup for tests that start the whole application on PostgreSQL. Every subclass uses the
 * same properties so that Spring reuses one context and one database container.
 *
 * <p>Users are created by the local bootstrap (the administrator and the role catalog) and by
 * direct inserts as test fixtures only; the application ships no built-in user or password.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "koiki.identity.login-attempt.source-hmac-key-id=equipment-test",
        // Test-only key (Base64 of 32 bytes); real keys come from the deployment environment.
        "koiki.identity.login-attempt.source-hmac-key=c2NhZmZvbGQtdGVzdC1obWFjLWtleS0zMi1ieXRlcyE=",
        // The test network cannot reach the breached-password service.
        "equipment.password-check.mode=offline",
        "server.servlet.session.cookie.secure=false"})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(PostgreSqlTestConfiguration.class)
public abstract class IntegrationTestSupport {

    protected static final String PASSWORD = "equipment-test-password-0001";
    protected static final String ADMIN = "admin@example.test";

    @Autowired protected MockMvc mvc;
    @Autowired protected JdbcClient jdbc;
    @Autowired protected PasswordEncoder encoder;
    @Autowired protected PlatformTransactionManager transactionManager;
    @Autowired protected BusinessAuditRecorder audit;
    @Autowired protected Clock clock;

    @AfterEach
    void cleanDatabase() {
        for (String table : new String[] {"lending_reservation", "lending_asset", "asset_item", "member_profile",
                "koiki_session_attributes", "koiki_session", "koiki_login_attempt", "koiki_user_role",
                "koiki_role_permission", "koiki_password_credential", "koiki_user", "koiki_role",
                "koiki_permission", "koiki_audit_event"}) {
            jdbc.sql("delete from " + table).update();
        }
    }

    protected LocalAdminProvisioner provisioner() {
        return new LocalAdminProvisioner(jdbc, encoder, transactionManager, audit, clock);
    }

    /** Creates the initial administrator and the role catalog, as the local bootstrap does. */
    protected UUID bootstrapAdmin() {
        char[] password = PASSWORD.toCharArray();
        try {
            provisioner().create(ADMIN, "管理者", password);
        } finally {
            Arrays.fill(password, '\0');
        }
        return userId(ADMIN);
    }

    /** Inserts an active user with the given role codes. The role catalog must exist. */
    protected UUID user(String email, String... roles) {
        UUID userId = UUID.randomUUID();
        jdbc.sql("""
                insert into koiki_user(user_id, email, canonical_email, status, version)
                values (:id, :email, :email, 'ACTIVE', 0)
                """).param("id", userId).param("email", email).update();
        jdbc.sql("insert into koiki_password_credential(user_id, encoded_password) values (:id, :password)")
                .param("id", userId).param("password", encoder.encode(PASSWORD)).update();
        for (String role : roles) {
            jdbc.sql("""
                    insert into koiki_user_role(user_id, role_id)
                    select :user, role_id from koiki_role where role_code = :code
                    """).param("user", userId).param("code", role).update();
        }
        Instant now = clock.instant();
        jdbc.sql("""
                insert into member_profile(user_id, email, display_name, created_at, updated_at, version)
                values (:id, :email, :name, :now, :now, 0)
                """).param("id", userId).param("email", email).param("name", email.substring(0, email.indexOf('@')))
                .param("now", java.sql.Timestamp.from(now)).update();
        return userId;
    }

    protected Cookie login(String email) throws Exception {
        MvcResult result = mvc.perform(post("/login").with(csrf()).param("username", email).param("password", PASSWORD))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/")).andReturn();
        return Objects.requireNonNull(result.getResponse().getCookie("SESSION"));
    }

    protected UUID userId(String email) {
        return jdbc.sql("select user_id from koiki_user where canonical_email = :email").param("email", email)
                .query(UUID.class).single();
    }

    protected LocalDate today() {
        return LocalDate.now(clock);
    }

    protected long count(String sql) {
        return jdbc.sql(sql).query(Long.class).single();
    }

    protected static UUID idFromRedirect(MvcResult result) {
        String url = Objects.requireNonNull(result.getResponse().getRedirectedUrl());
        return UUID.fromString(url.substring(url.lastIndexOf('/') + 1));
    }
}
