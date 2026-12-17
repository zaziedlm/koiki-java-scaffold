package com.example.equipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Login, logout, CSRF and route authorization for the three roles. */
class ApplicationSecurityTest extends IntegrationTestSupport {

    @Test
    void appliesFrameworkAndApplicationMigrations() {
        assertThat(count("""
                select count(*) from information_schema.tables
                where table_name in ('koiki_user', 'koiki_session', 'koiki_audit_event',
                                     'member_profile', 'asset_item', 'lending_asset', 'lending_reservation')
                """)).isEqualTo(7);
    }

    @Test
    void redirectsAnonymousRequestsToLogin() throws Exception {
        for (String path : new String[] {"/", "/lending/assets", "/lending/manage", "/assets", "/members"}) {
            mvc.perform(get(path)).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
        }
        mvc.perform(get("/login")).andExpect(status().isOk()).andExpect(content().string(containsString("ログイン")));
    }

    @Test
    void deniesRoutesWithoutAnApplicationChain() throws Exception {
        int status = mvc.perform(get("/unmapped")).andReturn().getResponse().getStatus();
        assertThat(status).isIn(401, 403);
    }

    @Test
    void rejectsLoginWithoutCsrfToken() throws Exception {
        mvc.perform(post("/login").param("username", ADMIN).param("password", PASSWORD))
                .andExpect(status().isForbidden());
    }

    @Test
    void logsInWithJdbcSessionAndLogsOut() throws Exception {
        bootstrapAdmin();
        UUID userId = user("lending-user@example.test", Permissions.ROLE_USER);

        Cookie session = login("lending-user@example.test");
        assertThat(session.getSecure()).isFalse();
        assertThat(session.isHttpOnly()).isTrue();
        assertThat(session.getAttribute("SameSite")).isEqualTo("Lax");

        mvc.perform(get("/").cookie(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("lending-user@example.test")))
                .andExpect(content().string(containsString("自分の予約")));
        assertThat(sessionsOf(userId)).isEqualTo(1);

        mvc.perform(post("/logout").with(csrf()).cookie(session)).andExpect(status().is3xxRedirection());
        assertThat(sessionsOf(userId)).isZero();
        mvc.perform(get("/").cookie(session)).andExpect(status().is3xxRedirection());
    }

    @Test
    void rejectsWrongPassword() throws Exception {
        bootstrapAdmin();
        mvc.perform(post("/login").with(csrf()).param("username", ADMIN).param("password", "wrong-password-000001"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void eachRoleReachesOnlyItsOwnScreens() throws Exception {
        bootstrapAdmin();
        user("staff@example.test", Permissions.ROLE_STAFF);
        user("user@example.test", Permissions.ROLE_USER);
        user("norole@example.test");

        Cookie admin = login(ADMIN);
        expect(admin, "/members", 200);
        expect(admin, "/assets", 403);
        expect(admin, "/lending/assets", 403);
        expect(admin, "/lending/manage", 403);

        Cookie staff = login("staff@example.test");
        expect(staff, "/members", 403);
        expect(staff, "/assets", 200);
        expect(staff, "/lending/assets", 200);
        expect(staff, "/lending/manage", 200);
        expect(staff, "/lending/my", 403);

        Cookie user = login("user@example.test");
        expect(user, "/members", 403);
        expect(user, "/assets", 403);
        expect(user, "/lending/assets", 200);
        expect(user, "/lending/my", 200);
        expect(user, "/lending/manage", 403);
        mvc.perform(post("/lending/manage/reservations/" + UUID.randomUUID() + "/approve").with(csrf())
                .cookie(user).param("version", "0")).andExpect(status().isForbidden());

        Cookie none = login("norole@example.test");
        mvc.perform(get("/").cookie(none)).andExpect(status().isOk())
                .andExpect(content().string(containsString("ロールが割り当てられていません")));
        expect(none, "/lending/assets", 403);
    }

    @Test
    void rejectsStateChangesWithoutCsrfToken() throws Exception {
        bootstrapAdmin();
        user("staff@example.test", Permissions.ROLE_STAFF);
        Cookie staff = login("staff@example.test");
        mvc.perform(post("/assets").cookie(staff).param("assetNumber", "PC-1").param("name", "PC")
                .param("category", "LAPTOP").param("location", "3F")).andExpect(status().isForbidden());
        assertThat(count("select count(*) from asset_item")).isZero();
    }

    private void expect(Cookie session, String path, int expected) throws Exception {
        assertThat(mvc.perform(get(path).cookie(session)).andReturn().getResponse().getStatus())
                .as(path).isEqualTo(expected);
    }

    private int sessionsOf(UUID userId) {
        return jdbc.sql("select count(*) from koiki_session where principal_name = :name")
                .param("name", userId.toString()).query(Integer.class).single();
    }
}
