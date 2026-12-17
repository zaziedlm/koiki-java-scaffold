package com.example.equipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** The asset ledger and its copy in the lending module. */
class AssetLedgerTest extends IntegrationTestSupport {

    private Cookie staff;

    @BeforeEach
    void signIn() throws Exception {
        bootstrapAdmin();
        user("staff@example.test", Permissions.ROLE_STAFF);
        staff = login("staff@example.test");
    }

    @Test
    void registersNormalizedNumbersAndRefusesDuplicates() throws Exception {
        UUID id = idFromRedirect(register("pc-0001", "ノートPC").andExpect(status().is3xxRedirection()).andReturn());
        assertThat(jdbc.sql("select asset_number from asset_item where asset_id = :id").param("id", id)
                .query(String.class).single()).isEqualTo("PC-0001");
        register("PC-0001", "別のPC").andExpect(status().isOk())
                .andExpect(content().string(containsString("既に登録されています")));
        register("bad number", "PC").andExpect(status().isOk());
        assertThat(count("select count(*) from asset_item")).isEqualTo(1);
        assertThat(count("select count(*) from koiki_audit_event where event_type = 'ASSET' and action = 'REGISTER'"))
                .isEqualTo(1);
    }

    @Test
    void updatesReachTheLendingCatalog() throws Exception {
        UUID id = idFromRedirect(register("CAM-01", "カメラ").andExpect(status().is3xxRedirection()).andReturn());
        mvc.perform(post("/assets/" + id).with(csrf()).cookie(staff).param("assetNumber", "CAM-01")
                        .param("name", "デジタルカメラ").param("category", "CAMERA").param("location", "本社5F")
                        .param("note", "予備バッテリー付き").param("version", "0"))
                .andExpect(flash().attribute("notice", "備品の情報を更新しました。"));
        assertThat(jdbc.sql("select name || '/' || category || '/' || location from lending_asset")
                .query(String.class).single()).isEqualTo("デジタルカメラ/カメラ/本社5F");

        mvc.perform(post("/assets/" + id).with(csrf()).cookie(staff).param("assetNumber", "CAM-01")
                        .param("name", "古い画面").param("category", "CAMERA").param("location", "本社5F")
                        .param("note", "").param("version", "0"))
                .andExpect(flash().attribute("error", containsString("他の操作")));

        mvc.perform(get("/assets").cookie(staff).param("category", "CAMERA")).andExpect(status().isOk())
                .andExpect(content().string(containsString("デジタルカメラ")));
        mvc.perform(get("/assets").cookie(staff).param("category", "LAPTOP")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("デジタルカメラ"))));
        mvc.perform(get("/assets/" + UUID.randomUUID()).cookie(staff)).andExpect(status().isNotFound());
    }

    private ResultActions register(String number, String name) throws Exception {
        return mvc.perform(post("/assets").with(csrf()).cookie(staff).param("assetNumber", number)
                .param("name", name).param("category", "LAPTOP").param("location", "本社3F").param("note", ""));
    }
}
