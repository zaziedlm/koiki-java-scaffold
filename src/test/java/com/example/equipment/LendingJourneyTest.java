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
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** Drives the request → approve → lend → return flow and its guards through the screens. */
class LendingJourneyTest extends IntegrationTestSupport {

    private Cookie staff;
    private Cookie otherStaff;
    private Cookie alice;
    private Cookie bob;

    @BeforeEach
    void users() throws Exception {
        bootstrapAdmin();
        user("staff@example.test", Permissions.ROLE_STAFF);
        user("staff2@example.test", Permissions.ROLE_STAFF);
        user("alice@example.test", Permissions.ROLE_USER);
        user("bob@example.test", Permissions.ROLE_USER);
        staff = login("staff@example.test");
        otherStaff = login("staff2@example.test");
        alice = login("alice@example.test");
        bob = login("bob@example.test");
    }

    @Test
    void requestApproveLendAndReturn() throws Exception {
        UUID asset = registerAsset(staff, "pc-0001", "ノートPC 1号機");
        assertThat(jdbc.sql("select asset_number from asset_item").query(String.class).single()).isEqualTo("PC-0001");
        assertThat(jdbc.sql("select name from lending_asset where asset_id = :id").param("id", asset)
                .query(String.class).single()).isEqualTo("ノートPC 1号機");

        mvc.perform(get("/lending/assets").cookie(alice).param("q", "PC-0001")).andExpect(status().isOk())
                .andExpect(content().string(containsString("ノートPC 1号機")))
                .andExpect(content().string(containsString("本日貸出可")));

        UUID reservation = request(alice, asset, today(), today().plusDays(2));
        assertThat(stateOf(reservation)).isEqualTo("REQUESTED");
        mvc.perform(get("/lending/reservations/" + reservation).cookie(alice)).andExpect(status().isOk())
                .andExpect(content().string(containsString("予約を取り消す")))
                .andExpect(content().string(not(containsString("承認する"))));
        mvc.perform(get("/lending/reservations/" + reservation).cookie(bob)).andExpect(status().isForbidden());

        // Bob cannot book an overlapping period while Alice's request holds the item.
        mvc.perform(post("/lending/assets/" + asset + "/reservations").with(csrf()).cookie(bob)
                        .param("startDate", today().plusDays(2).toString())
                        .param("endDate", today().plusDays(3).toString()).param("purpose", "出張"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("他の予約と重なっています")));
        assertThat(count("select count(*) from lending_reservation")).isEqualTo(1);

        command(staff, reservation, "approve", 0).andExpect(flash().attribute("notice", "予約を承認しました。"));
        assertThat(stateOf(reservation)).isEqualTo("APPROVED");
        // A stale version is refused and changes nothing.
        command(staff, reservation, "reject", 0, "reason", "x")
                .andExpect(flash().attribute("error", containsString("他の操作で予約が更新されました")));
        assertThat(stateOf(reservation)).isEqualTo("APPROVED");

        mvc.perform(get("/").cookie(staff)).andExpect(status().isOk())
                .andExpect(content().string(containsString("本日貸出できる承認済み")));
        command(staff, reservation, "lend", 1).andExpect(flash().attribute("notice", "貸出を記録しました。"));
        assertThat(stateOf(reservation)).isEqualTo("LENT");

        // A lent item cannot be retired.
        long assetVersion = jdbc.sql("select version from asset_item").query(Long.class).single();
        mvc.perform(post("/assets/" + asset + "/retire").with(csrf()).cookie(staff)
                        .param("version", Long.toString(assetVersion)))
                .andExpect(flash().attribute("error", containsString("貸出中のため廃棄できません")));
        assertThat(jdbc.sql("select status from asset_item").query(String.class).single()).isEqualTo("ACTIVE");

        command(otherStaff, reservation, "return", 2).andExpect(flash().attribute("notice", "返却を記録しました。"));
        assertThat(stateOf(reservation)).isEqualTo("RETURNED");
        mvc.perform(get("/lending/my").cookie(alice)).andExpect(status().isOk())
                .andExpect(content().string(containsString("返却済み")));

        assertThat(jdbc.sql("""
                select action from koiki_audit_event where event_type = 'LENDING' order by occurred_at, action
                """).query(String.class).list()).containsExactlyInAnyOrder("REQUEST", "APPROVE", "LEND", "RETURN");
    }

    @Test
    void staffWhoAlsoRequestsCannotApproveTheirOwnReservation() throws Exception {
        user("both@example.test", Permissions.ROLE_STAFF, Permissions.ROLE_USER);
        Cookie both = login("both@example.test");
        UUID asset = registerAsset(staff, "CAM-01", "カメラ");
        UUID reservation = request(both, asset, today().plusDays(1), today().plusDays(1));

        command(both, reservation, "approve", 0)
                .andExpect(flash().attribute("error", containsString("自分の予約は承認・却下できません")));
        assertThat(stateOf(reservation)).isEqualTo("REQUESTED");
        mvc.perform(get("/lending/reservations/" + reservation).cookie(both)).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("承認する"))));

        command(staff, reservation, "reject", 0, "reason", "点検日のため")
                .andExpect(flash().attribute("notice", "予約を却下しました。"));
        assertThat(stateOf(reservation)).isEqualTo("REJECTED");
    }

    @Test
    void lendingWaitsForTheStartDateAndRejectedRequestsFreeThePeriod() throws Exception {
        UUID asset = registerAsset(staff, "PJ-01", "プロジェクター");
        UUID future = request(alice, asset, today().plusDays(3), today().plusDays(4));
        command(staff, future, "approve", 0);
        command(staff, future, "lend", 1)
                .andExpect(flash().attribute("error", containsString("予約期間中")));
        assertThat(stateOf(future)).isEqualTo("APPROVED");

        command(staff, future, "cancel", 1, "reason", "")
                .andExpect(flash().attribute("error", "理由を入力してください。"));
        command(staff, future, "cancel", 1, "reason", "故障のため")
                .andExpect(flash().attribute("notice", "予約を取り消しました。"));
        assertThat(stateOf(future)).isEqualTo("CANCELLED");

        UUID again = request(bob, asset, today().plusDays(3), today().plusDays(4));
        assertThat(stateOf(again)).isEqualTo("REQUESTED");
    }

    @Test
    void requesterCancelsOnlyTheirOwnReservation() throws Exception {
        UUID asset = registerAsset(staff, "TAB-01", "タブレット");
        UUID reservation = request(alice, asset, today(), today());

        mvc.perform(post("/lending/reservations/" + reservation + "/cancel").with(csrf()).cookie(bob)
                        .param("version", "0"))
                .andExpect(flash().attribute("error", "申請者本人だけが取り消せます。"));
        assertThat(stateOf(reservation)).isEqualTo("REQUESTED");

        mvc.perform(post("/lending/reservations/" + reservation + "/cancel").with(csrf()).cookie(alice)
                        .param("version", "0"))
                .andExpect(flash().attribute("notice", "予約を取り消しました。"));
        assertThat(stateOf(reservation)).isEqualTo("CANCELLED");
    }

    @Test
    void requestRulesAreShownOnTheForm() throws Exception {
        UUID asset = registerAsset(staff, "MON-01", "モニター");
        reject(asset, today().minusDays(1), today(), "開始日は今日以降");
        reject(asset, today(), today().plusDays(14), "14日以内");
        reject(asset, today().plusDays(91), today().plusDays(91), "90日先まで");
        reject(asset, today().plusDays(2), today().plusDays(1), "終了日は開始日以降");
        mvc.perform(post("/lending/assets/" + asset + "/reservations").with(csrf()).cookie(alice)
                        .param("startDate", today().toString()).param("endDate", today().toString())
                        .param("purpose", ""))
                .andExpect(status().isOk()).andExpect(content().string(containsString("利用目的を入力してください")));
        assertThat(count("select count(*) from lending_reservation")).isZero();
    }

    @Test
    void retiringAnItemCancelsOpenReservationsAndHidesIt() throws Exception {
        UUID asset = registerAsset(staff, "NET-01", "ルーター");
        UUID approved = request(alice, asset, today().plusDays(1), today().plusDays(1));
        command(staff, approved, "approve", 0);
        UUID requested = request(bob, asset, today().plusDays(5), today().plusDays(6));

        mvc.perform(post("/assets/" + asset + "/retire").with(csrf()).cookie(staff).param("version", "0"))
                .andExpect(flash().attribute("notice", containsString("廃棄")));
        assertThat(jdbc.sql("select status from asset_item").query(String.class).single()).isEqualTo("RETIRED");
        assertThat(stateOf(approved)).isEqualTo("CANCELLED");
        assertThat(stateOf(requested)).isEqualTo("CANCELLED");
        assertThat(jdbc.sql("select cancel_reason from lending_reservation where reservation_id = :id")
                .param("id", approved).query(String.class).single()).contains("廃棄");
        assertThat(jdbc.sql("select active from lending_asset").query(Boolean.class).single()).isFalse();

        mvc.perform(get("/lending/assets").cookie(alice)).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("ルーター"))));
        mvc.perform(post("/lending/assets/" + asset + "/reservations").with(csrf()).cookie(alice)
                        .param("startDate", today().toString()).param("endDate", today().toString())
                        .param("purpose", "会議"))
                .andExpect(content().string(containsString("この備品は現在貸出できません")));
    }

    @Test
    void overdueLoansAreCountedAndBlockTheNextLoan() throws Exception {
        UUID asset = registerAsset(staff, "AUD-01", "スピーカー");
        UUID first = request(alice, asset, today(), today());
        command(staff, first, "approve", 0);
        command(staff, first, "lend", 1);
        // Move the loan into the past: it ended yesterday and has not been returned.
        jdbc.sql("update lending_reservation set start_date = :start, end_date = :end where reservation_id = :id")
                .param("start", today().minusDays(3)).param("end", today().minusDays(1)).param("id", first).update();

        UUID next = request(bob, asset, today(), today().plusDays(1));
        command(staff, next, "approve", 0);
        command(staff, next, "lend", 1)
                .andExpect(flash().attribute("error", containsString("他の予約で貸出中です")));

        mvc.perform(get("/lending/manage").cookie(staff).param("filter", "OVERDUE")).andExpect(status().isOk())
                .andExpect(content().string(containsString("alice@example.test")))
                .andExpect(content().string(not(containsString("bob@example.test"))));
        mvc.perform(get("/lending/assets/" + asset).cookie(bob)).andExpect(status().isOk())
                .andExpect(content().string(containsString("延滞")));

        command(staff, first, "return", 2);
        command(staff, next, "lend", 1).andExpect(flash().attribute("notice", "貸出を記録しました。"));
    }

    private UUID registerAsset(Cookie session, String number, String name) throws Exception {
        var result = mvc.perform(post("/assets").with(csrf()).cookie(session).param("assetNumber", number)
                        .param("name", name).param("category", "LAPTOP").param("location", "本社3F")
                        .param("note", ""))
                .andExpect(status().is3xxRedirection()).andReturn();
        return idFromRedirect(result);
    }

    private UUID request(Cookie session, UUID asset, LocalDate start, LocalDate end) throws Exception {
        var result = mvc.perform(post("/lending/assets/" + asset + "/reservations").with(csrf()).cookie(session)
                        .param("startDate", start.toString()).param("endDate", end.toString())
                        .param("purpose", "会議で使用"))
                .andExpect(status().is3xxRedirection()).andReturn();
        return idFromRedirect(result);
    }

    private void reject(UUID asset, LocalDate start, LocalDate end, String message) throws Exception {
        mvc.perform(post("/lending/assets/" + asset + "/reservations").with(csrf()).cookie(alice)
                        .param("startDate", start.toString()).param("endDate", end.toString())
                        .param("purpose", "会議"))
                .andExpect(status().isOk()).andExpect(content().string(containsString(message)));
    }

    private ResultActions command(Cookie session, UUID reservation, String action, long version, String... params)
            throws Exception {
        var builder = post("/lending/manage/reservations/" + reservation + "/" + action).with(csrf()).cookie(session)
                .param("version", Long.toString(version));
        for (int i = 0; i + 1 < params.length; i += 2) {
            builder.param(params[i], params[i + 1]);
        }
        return mvc.perform(builder).andExpect(status().is3xxRedirection());
    }

    private String stateOf(UUID reservation) {
        return jdbc.sql("select status from lending_reservation where reservation_id = :id").param("id", reservation)
                .query(String.class).single();
    }
}
