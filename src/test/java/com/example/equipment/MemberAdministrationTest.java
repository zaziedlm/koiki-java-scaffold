package com.example.equipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Registering members and changing their roles, status and password through Identity. */
class MemberAdministrationTest extends IntegrationTestSupport {

    private UUID adminId;
    private Cookie admin;

    @BeforeEach
    void signIn() throws Exception {
        adminId = bootstrapAdmin();
        admin = login(ADMIN);
    }

    @Test
    void registersAMemberWhoCanSignInWithTheAssignedRole() throws Exception {
        UUID member = register("new.user@example.test", "新しい利用者", PASSWORD, Permissions.ROLE_USER);
        assertThat(jdbc.sql("select display_name from member_profile where user_id = :id").param("id", member)
                .query(String.class).single()).isEqualTo("新しい利用者");
        assertThat(count("select count(*) from koiki_audit_event where event_type = 'MEMBER' and action = 'REGISTER'"))
                .isEqualTo(1);
        mvc.perform(get("/members").cookie(admin).param("q", "新しい")).andExpect(status().isOk())
                .andExpect(content().string(containsString("new.user@example.test")));

        Cookie session = login("new.user@example.test");
        mvc.perform(get("/lending/assets").cookie(session)).andExpect(status().isOk());
        mvc.perform(get("/assets").cookie(session)).andExpect(status().isForbidden());
    }

    @Test
    void refusesDuplicateEmailsAndWeakPasswords() throws Exception {
        register("dup@example.test", "一人目", PASSWORD, Permissions.ROLE_USER);
        registerForm("DUP@example.test", "二人目", PASSWORD)
                .andExpect(status().isOk()).andExpect(content().string(containsString("既に登録されています")));
        registerForm("weak@example.test", "弱いパスワード", "123456789012345")
                .andExpect(status().isOk()).andExpect(content().string(containsString("入力内容を確認してください")));
        registerForm("short@example.test", "短い", "short")
                .andExpect(status().isOk()).andExpect(content().string(containsString("15〜128文字")));
        assertThat(count("select count(*) from koiki_user")).isEqualTo(2);
    }

    @Test
    void roleChangesTakeEffectAtTheNextSignIn() throws Exception {
        UUID member = register("promote@example.test", "昇格", PASSWORD, Permissions.ROLE_USER);
        Cookie before = login("promote@example.test");

        mvc.perform(post("/members/" + member + "/roles").with(csrf()).cookie(admin)
                        .param("roles", Permissions.ROLE_STAFF).param("version", Long.toString(version(member))))
                .andExpect(flash().attribute("notice", containsString("ロールを変更しました")));
        assertThat(jdbc.sql("""
                select r.role_code from koiki_user_role ur join koiki_role r on r.role_id = ur.role_id
                where ur.user_id = :id
                """).param("id", member).query(String.class).list()).containsExactly(Permissions.ROLE_STAFF);
        // The member's earlier session no longer carries the old authorities.
        mvc.perform(get("/lending/my").cookie(before)).andExpect(status().is3xxRedirection());

        Cookie after = login("promote@example.test");
        mvc.perform(get("/assets").cookie(after)).andExpect(status().isOk());
        mvc.perform(get("/lending/my").cookie(after)).andExpect(status().isForbidden());
    }

    @Test
    void administratorCannotLockThemselvesOut() throws Exception {
        mvc.perform(post("/members/" + adminId + "/roles").with(csrf()).cookie(admin)
                        .param("roles", Permissions.ROLE_STAFF).param("version", Long.toString(version(adminId))))
                .andExpect(flash().attribute("error", containsString("自分自身の管理者ロール")));
        mvc.perform(post("/members/" + adminId + "/status").with(csrf()).cookie(admin)
                        .param("active", "false").param("version", Long.toString(version(adminId))))
                .andExpect(flash().attribute("error", containsString("自分自身の管理者ロール")));
        mvc.perform(get("/members").cookie(admin)).andExpect(status().isOk());
    }

    @Test
    void disabledMembersCannotSignInAndPasswordResetWorks() throws Exception {
        UUID member = register("leaver@example.test", "退職予定", PASSWORD, Permissions.ROLE_USER);

        mvc.perform(post("/members/" + member + "/status").with(csrf()).cookie(admin)
                        .param("active", "false").param("version", Long.toString(version(member))))
                .andExpect(flash().attribute("notice", "利用者を無効にしました。"));
        mvc.perform(post("/login").with(csrf()).param("username", "leaver@example.test").param("password", PASSWORD))
                .andExpect(redirectedUrl("/login?error"));

        mvc.perform(post("/members/" + member + "/status").with(csrf()).cookie(admin)
                        .param("active", "true").param("version", Long.toString(version(member))))
                .andExpect(flash().attribute("notice", "利用者を有効にしました。"));
        String newPassword = "equipment-reset-password-0002";
        mvc.perform(post("/members/" + member + "/password").with(csrf()).cookie(admin)
                        .param("password", newPassword).param("confirmPassword", newPassword)
                        .param("version", Long.toString(version(member))))
                .andExpect(flash().attribute("notice", "パスワードを再設定しました。"));
        mvc.perform(post("/login").with(csrf()).param("username", "leaver@example.test").param("password", newPassword))
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void renameChecksTheProfileVersion() throws Exception {
        UUID member = register("rename@example.test", "旧名", PASSWORD, Permissions.ROLE_USER);
        mvc.perform(post("/members/" + member + "/rename").with(csrf()).cookie(admin)
                        .param("displayName", "新名").param("version", "0"))
                .andExpect(flash().attribute("notice", "表示名を変更しました。"));
        mvc.perform(post("/members/" + member + "/rename").with(csrf()).cookie(admin)
                        .param("displayName", "古い画面から").param("version", "0"))
                .andExpect(flash().attribute("error", containsString("他の操作で利用者が更新されました")));
        mvc.perform(get("/members/" + member).cookie(admin)).andExpect(status().isOk())
                .andExpect(content().string(containsString("新名")));
        mvc.perform(get("/members/" + UUID.randomUUID()).cookie(admin)).andExpect(status().isNotFound());
    }

    private UUID register(String email, String name, String password, String role) throws Exception {
        return idFromRedirect(registerForm(email, name, password, role)
                .andExpect(status().is3xxRedirection()).andReturn());
    }

    private org.springframework.test.web.servlet.ResultActions registerForm(String email, String name,
            String password, String... roles) throws Exception {
        var builder = post("/members").with(csrf()).cookie(admin).param("email", email).param("displayName", name)
                .param("password", password).param("confirmPassword", password);
        builder.param("roles", roles.length == 0 ? new String[] {Permissions.ROLE_USER} : roles);
        return mvc.perform(builder);
    }

    private long version(UUID userId) {
        return jdbc.sql("select version from koiki_user where user_id = :id").param("id", userId)
                .query(Long.class).single();
    }
}
