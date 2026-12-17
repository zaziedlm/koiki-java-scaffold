package com.example.equipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

class LocalAdminProvisionerTest extends IntegrationTestSupport {

    @Autowired private ApplicationContext context;

    @Test
    void initialAdminCanLogInAndRoleCatalogIsReady() throws Exception {
        assertThat(context.containsBean("localAdminBootstrapRunner")).isFalse();
        create(provisioner(), "  Admin@example.test  ", "  管理者  ", PASSWORD);
        assertThat(jdbc.sql("select canonical_email from koiki_user").query(String.class).single())
                .isEqualTo(ADMIN);
        String encoded = jdbc.sql("select encoded_password from koiki_password_credential")
                .query(String.class).single();
        assertThat(encoded).isNotEqualTo(PASSWORD);
        assertThat(encoder.matches(PASSWORD, encoded)).isTrue();
        assertThat(jdbc.sql("select role_code from koiki_role order by role_code").query(String.class).list())
                .containsExactly("APP_ADMIN", "EQUIPMENT_STAFF", "EQUIPMENT_USER");
        assertThat(jdbc.sql("""
                select p.permission_code from koiki_role r
                join koiki_role_permission rp on rp.role_id = r.role_id
                join koiki_permission p on p.permission_id = rp.permission_id
                where r.role_code = 'EQUIPMENT_STAFF' order by p.permission_code
                """).query(String.class).list()).containsExactly("EQUIPMENT:MANAGE", "LENDING:PROCESS");
        assertThat(jdbc.sql("select display_name from member_profile").query(String.class).single())
                .isEqualTo("管理者");
        assertThat(count("select count(*) from koiki_audit_event where action = 'CREATE_INITIAL_ADMIN'"))
                .isEqualTo(1);

        var session = login(ADMIN);
        mvc.perform(get("/").cookie(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("利用者管理")));
    }

    @Test
    void repeatRegistrationRefusesToChangeTheExistingAccount() {
        var provisioner = provisioner();
        create(provisioner, ADMIN, "管理者", PASSWORD);
        String encoded = jdbc.sql("select encoded_password from koiki_password_credential")
                .query(String.class).single();
        assertThatThrownBy(() -> create(provisioner, "other@example.test", "別の管理者", "another-test-password-0002"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("already has users");
        assertThat(count("select count(*) from koiki_user")).isEqualTo(1);
        assertThat(jdbc.sql("select encoded_password from koiki_password_credential")
                .query(String.class).single()).isEqualTo(encoded);
    }

    @Test
    void invalidInputCreatesNothing() {
        var provisioner = provisioner();
        assertThatThrownBy(() -> create(provisioner, ADMIN, "管理者", "short"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> create(provisioner, ADMIN, "   ", PASSWORD))
                .isInstanceOf(IllegalArgumentException.class);
        assertEmpty();
    }

    @Test
    void auditFailureRollsBackAllProvisionedState() {
        var provisioner = new LocalAdminProvisioner(jdbc, encoder, transactionManager, event -> {
            throw new IllegalStateException("injected audit failure");
        }, clock);
        assertThatThrownBy(() -> create(provisioner, ADMIN, "管理者", PASSWORD))
                .isInstanceOf(IllegalStateException.class).hasMessage("injected audit failure");
        assertEmpty();
    }

    private void assertEmpty() {
        for (String table : new String[] {"koiki_user", "koiki_password_credential", "koiki_role",
                "koiki_permission", "koiki_user_role", "koiki_role_permission", "koiki_audit_event",
                "member_profile"}) {
            assertThat(count("select count(*) from " + table)).as(table).isZero();
        }
    }

    private static void create(LocalAdminProvisioner provisioner, String email, String name, String password) {
        char[] characters = password.toCharArray();
        try {
            provisioner.create(email, name, characters);
        } finally {
            Arrays.fill(characters, '\0');
        }
    }
}
