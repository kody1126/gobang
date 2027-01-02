package com.example.demo;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.DigestUtils;

import com.example.demo.game.GameState;
import com.example.demo.game.Point;
import com.example.demo.model.GameRecord;
import com.example.demo.model.User;
import com.example.demo.security.PlayerPrincipal;
import com.example.demo.service.GameRecordService;
import com.example.demo.service.GameStateService;
import com.example.demo.service.UserService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource("classpath:application-test.properties")
@AutoConfigureMockMvc
@Transactional
class DemoApplicationTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserService users;
    @Autowired GameRecordService records;
    @Autowired GameStateService games;
    @Autowired PasswordEncoder passwords;

    private PlayerPrincipal account(String name, String role) {
        User user = new User(name, "unused", role);
        users.save(user);
        return new PlayerPrincipal(user);
    }

    private JsonNode read(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    @Test
    void noImplicitAccountsAndRegistrationSupportsPhoneLogin() throws Exception {
        assertThat(users.count()).isZero();
        mvc.perform(post("/register").with(csrf()).param("username", "小明")
                .param("phone", "13900000001").param("password", "a-test-password").param("role", "ADMIN"))
            .andExpect(redirectedUrl("/login"));
        User registered = users.getByUsername("小明");
        assertThat(registered.getRole()).isEqualTo("USER");
        assertThat(registered.getPassword()).startsWith("{pbkdf2");
        mvc.perform(post("/login").with(csrf()).param("username", "13900000001")
                .param("password", "a-test-password"))
            .andExpect(authenticated().withUsername("小明"))
            .andExpect(redirectedUrl("/startgame"));
        mvc.perform(post("/register").with(csrf()).param("username", "重复")
                .param("phone", "13900000001").param("password", "a-test-password"))
            .andExpect(redirectedUrl("/register")).andExpect(flash().attributeExists("error"));
        assertThat(users.count()).isOne();
    }

    @Test
    void successfulLoginUpgradesLegacyPasswordOnlyOnce() throws Exception {
        String raw = "old-test-password";
        String legacy = DigestUtils.md5DigestAsHex(raw.getBytes(StandardCharsets.UTF_8));
        users.save(new User("legacy", legacy, "USER"));
        mvc.perform(post("/login").with(csrf()).param("username", "legacy").param("password", "incorrect"))
            .andExpect(unauthenticated());
        assertThat(users.getByUsername("legacy").getPassword()).isEqualTo(legacy);
        mvc.perform(post("/login").with(csrf()).param("username", "legacy").param("password", raw))
            .andExpect(authenticated());
        String upgraded = users.getByUsername("legacy").getPassword();
        assertThat(upgraded).startsWith("{pbkdf2");
        assertThat(passwords.matches(raw, upgraded)).isTrue();
        mvc.perform(post("/login").with(csrf()).param("username", "legacy").param("password", raw))
            .andExpect(authenticated());
        assertThat(users.getByUsername("legacy").getPassword()).isEqualTo(upgraded);
    }

    @Test
    void passwordChangeRequiresCurrentPasswordAndLogsOut() throws Exception {
        users.createUser("old", "previous-value", null, "USER");
        PlayerPrincipal player = new PlayerPrincipal(users.getByUsername("old"));
        mvc.perform(post("/account/password").with(user(player)).with(csrf())
                .param("currentPassword", "incorrect").param("newPassword", "updated-value")
                .param("confirmation", "updated-value"))
            .andExpect(redirectedUrl("/account/password")).andExpect(flash().attributeExists("error"));
        assertThat(passwords.matches("previous-value", users.getByUsername("old").getPassword())).isTrue();
        mvc.perform(post("/account/password").with(user(player)).with(csrf())
                .param("currentPassword", "previous-value").param("newPassword", "updated-value")
                .param("confirmation", "updated-value"))
            .andExpect(redirectedUrl("/login?changed")).andExpect(unauthenticated());
        assertThat(passwords.matches("updated-value", users.getByUsername("old").getPassword())).isTrue();
    }

    @Test
    void passwordChangeShowsChangedNoticeOnCurrentSessionAndExpiresOtherSessions() throws Exception {
        users.createUser("multi", "previous-value", null, "USER");
        MockHttpSession current = (MockHttpSession) mvc.perform(post("/login").with(csrf())
                .param("username", "multi").param("password", "previous-value"))
            .andExpect(authenticated()).andReturn().getRequest().getSession(false);
        MockHttpSession other = (MockHttpSession) mvc.perform(post("/login").with(csrf())
                .param("username", "multi").param("password", "previous-value"))
            .andExpect(authenticated()).andReturn().getRequest().getSession(false);

        mvc.perform(post("/account/password").session(current).with(csrf())
                .param("currentPassword", "previous-value").param("newPassword", "updated-value")
                .param("confirmation", "updated-value"))
            .andExpect(redirectedUrl("/login?changed"));
        mvc.perform(get("/login?changed").session(current))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("密码已修改，请重新登录")));
        mvc.perform(get("/startgame").session(other))
            .andExpect(redirectedUrl("/login?expired"));
    }

    @Test
    void registrationAndLoginTrimWhitespaceAndActuatorRequiresAdmin() throws Exception {
        mvc.perform(post("/register").with(csrf()).param("username", "  空格用户  ")
                .param("phone", " 13900000009 ").param("password", "a-test-password"))
            .andExpect(redirectedUrl("/login"));
        mvc.perform(post("/login").with(csrf()).param("username", " 13900000009 ")
                .param("password", "a-test-password"))
            .andExpect(authenticated().withUsername("空格用户"));

        PlayerPrincipal regular = account("regular", "USER");
        PlayerPrincipal admin = account("sysadmin", "ADMIN");
        mvc.perform(get("/actuator/health").with(user(regular))).andExpect(status().isForbidden());
        mvc.perform(get("/actuator/health").with(user(admin))).andExpect(status().isOk());
    }

    @Test
    void writesRequireCsrfAndOldGetRequestsCannotClearState() throws Exception {
        PlayerPrincipal player = account("A", "USER");
        mvc.perform(get("/game/current").header("X-Requested-With", "XMLHttpRequest"))
            .andExpect(status().isUnauthorized());
        mvc.perform(post("/register")).andExpect(status().isForbidden());
        mvc.perform(post("/move").with(user(player))).andExpect(status().isForbidden());
        mvc.perform(post("/game/save").with(user(player))).andExpect(status().isForbidden());
        mvc.perform(delete("/game/delete/1").with(user(player))).andExpect(status().isForbidden());
        mvc.perform(get("/reset").with(user(player))).andExpect(status().isMethodNotAllowed());
        mvc.perform(get("/admin/dashboard").with(user(player))).andExpect(status().isForbidden());
    }

    @Test
    void aMoveRefreshAndStaleClickAllUseTheSameServerPosition() throws Exception {
        PlayerPrincipal player = account("A", "USER");
        String version = read(mvc.perform(get("/game/current").with(user(player)))
                .andExpect(status().isOk()).andReturn()).get("version").asText();
        mvc.perform(post("/move").with(user(player)).with(csrf()).param("version", version)
                .param("x", "4").param("y", "3").param("player", "black"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.currentPlayer").value("white"))
            .andExpect(jsonPath("$.board[3][4]").value("black")).andExpect(jsonPath("$.gameOver").value(false));
        mvc.perform(post("/move").with(user(player)).with(csrf()).param("version", version)
                .param("x", "5").param("y", "3").param("player", "black"))
            .andExpect(status().isConflict());
        mvc.perform(get("/game/current").with(user(player)))
            .andExpect(jsonPath("$.moveCount").value(1)).andExpect(jsonPath("$.board[3][4]").value("black"));
    }

    @Test
    void guestOnlySeesAnExplicitlySharedGameAndStopsOnReset() throws Exception {
        PlayerPrincipal player = account("A", "USER");
        GameState game = games.current(player.getId());
        String room = game.roomId().toString();
        mvc.perform(get("/spectate")).andExpect(status().isOk());
        mvc.perform(get("/api/game-state").param("room", room)).andExpect(status().isNotFound());
        mvc.perform(post("/game/share").with(user(player)).with(csrf()).param("version", game.getVersion()))
            .andExpect(status().isOk());
        String etag = mvc.perform(get("/api/game-state").param("room", room)).andExpect(status().isOk())
            .andExpect(jsonPath("$.roomId").value(room)).andExpect(jsonPath("$.username").doesNotExist())
            .andReturn().getResponse().getHeader("ETag");
        mvc.perform(get("/api/game-state").param("room", room).header("If-None-Match", etag))
            .andExpect(status().isNotModified());
        mvc.perform(get("/game/current").with(user(player))).andExpect(jsonPath("$.shared").value(true));
        mvc.perform(post("/reset").with(user(player)).with(csrf()).param("version", game.getVersion())
                .param("aiMode", "true")).andExpect(status().isConflict());
        Long id = records.saveFor(player, game);
        mvc.perform(post("/game/load/" + id).with(user(player)).with(csrf()).param("version", game.getVersion()))
            .andExpect(status().isConflict());
        mvc.perform(post("/reset").with(user(player)).with(csrf()).param("version", game.getVersion())
                .param("aiMode", "true").param("closeShared", "false")).andExpect(status().isConflict());
        mvc.perform(get("/api/game-state").param("room", room)).andExpect(status().isOk());
        mvc.perform(post("/reset").with(user(player)).with(csrf()).param("version", game.getVersion())
                .param("aiMode", "true").param("closeShared", "true"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.aiMode").value(true));
        mvc.perform(get("/game/current").with(user(player))).andExpect(jsonPath("$.shared").value(false));
        mvc.perform(get("/api/game-state").param("room", room)).andExpect(status().isNotFound());
    }

    @Test
    void revokingAnInvitationPreservesPlayAndDisablesThePreviousLink() throws Exception {
        PlayerPrincipal owner = account("棋手", "USER");
        Long id = owner.getId();
        GameState initial = games.current(id);
        GameState played = games.play(id, initial.getVersion(), new Point(7, 7), "black");
        games.share(id, played.getVersion());
        mvc.perform(post("/game/unshare").with(user(owner)).param("version", played.getVersion()))
            .andExpect(status().isForbidden());
        mvc.perform(post("/game/unshare").with(user(owner)).with(csrf()).param("version", initial.getVersion()))
            .andExpect(status().isConflict());
        mvc.perform(get("/api/game-state").param("room", played.roomId().toString())).andExpect(status().isOk());
        mvc.perform(post("/game/unshare").with(user(owner)).with(csrf()).param("version", played.getVersion()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.board[7][7]").value("black"))
            .andExpect(jsonPath("$.currentPlayer").value("white"));
        GameState next = games.current(id);
        assertThat(next.history()).isEqualTo(played.history());
        assertThat(next.roomId()).isNotEqualTo(played.roomId());
        games.share(id, next.getVersion());
        mvc.perform(get("/api/game-state").param("room", played.roomId().toString())).andExpect(status().isNotFound());
        mvc.perform(get("/api/game-state").param("room", next.roomId().toString())).andExpect(status().isOk());
    }

    @Test
    void disablingAndDeletingAPlayerRevokesSpectatingEvenWithoutAnActiveSession() throws Exception {
        PlayerPrincipal admin = account("管理员", "ADMIN");
        Long id = account("棋手", "USER").getId();
        GameState game = games.play(id, games.current(id).getVersion(), new Point(1, 3), "black");
        games.share(id, game.getVersion());
        mvc.perform(post("/admin/users/{id}/toggle", id).with(user(admin)).with(csrf()))
            .andExpect(redirectedUrl("/admin/users"));
        mvc.perform(get("/api/game-state").param("room", game.roomId().toString())).andExpect(status().isNotFound());
        mvc.perform(post("/admin/users/{id}/toggle", id).with(user(admin)).with(csrf()))
            .andExpect(redirectedUrl("/admin/users"));
        GameState resumed = games.share(id, games.current(id).getVersion());
        assertThat(resumed.board()).isDeepEqualTo(game.board());
        assertThat(resumed.roomId()).isNotEqualTo(game.roomId());
        mvc.perform(post("/admin/users/{id}/delete", id).with(user(admin)).with(csrf()))
            .andExpect(redirectedUrl("/admin/users"));
        mvc.perform(get("/api/game-state").param("room", resumed.roomId().toString())).andExpect(status().isNotFound());
        assertThat(users.getById(id)).isNull();
    }

    @Test
    void saveUsesSessionAndServerBoardAndLimitsReadsAndDeletesToOwnerOrAdmin() throws Exception {
        PlayerPrincipal owner = account("owner", "USER");
        PlayerPrincipal other = account("other", "USER");
        PlayerPrincipal admin = account("admin", "ADMIN");
        GameState game = games.current(owner.getId());
        long id = read(mvc.perform(post("/game/save").with(user(owner)).with(csrf())
                .param("version", game.getVersion()).param("boardState", "invalid")
                .param("userId", other.getId().toString()).param("saveTime", "1"))
            .andExpect(status().isOk()).andReturn()).get("id").asLong();
        assertThat(records.getById(id).getUserId()).isEqualTo(owner.getId());
        assertThat(records.getById(id).getSaveTime()).isGreaterThan(1L);
        mvc.perform(get("/game/current").with(user(owner))).andExpect(jsonPath("$.saved").value(true));
        mvc.perform(get("/game/records").with(user(other))).andExpect(content().json("[]"));
        mvc.perform(get("/game/records").with(user(owner))).andExpect(jsonPath("$[0].username").value("owner"))
            .andExpect(jsonPath("$[0].boardState").doesNotExist());
        mvc.perform(post("/game/load/" + id).with(user(other)).with(csrf())
                .param("version", games.current(other.getId()).getVersion())).andExpect(status().isNotFound());
        mvc.perform(delete("/game/delete/" + id).with(user(other)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/game/load/" + id).with(user(owner)).with(csrf()).param("version", game.getVersion()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.moveCount").value(0));
        mvc.perform(get("/game/current").with(user(owner))).andExpect(jsonPath("$.saved").value(true));
        mvc.perform(get("/admin/dashboard").with(user(admin))).andExpect(status().isOk())
            .andExpect(content().string(containsString("owner")));
        mvc.perform(delete("/game/delete/" + id).with(user(admin)).with(csrf())).andExpect(status().isNoContent());
        assertThat(records.getById(id)).isNull();
        mvc.perform(get("/game/current").with(user(owner))).andExpect(jsonPath("$.saved").value(false));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentSavesCanOnlyClaimTheLastSlotOnce() throws Exception {
        PlayerPrincipal owner = account("last-slot", "USER");
        GameState game = GameState.start(false);
        var pool = Executors.newFixedThreadPool(8);
        try {
            for (int i = 0; i < 99; i++) records.saveFor(owner, game);
            var gate = new CountDownLatch(1);
            var results = new ArrayList<Future<Boolean>>();
            for (int i = 0; i < 8; i++) {
                results.add(pool.submit(() -> {
                    assertThat(gate.await(5, TimeUnit.SECONDS)).isTrue();
                    try {
                        records.saveFor(owner, game);
                        return true;
                    } catch (IllegalArgumentException e) {
                        assertThat(e).hasMessageContaining("100");
                        return false;
                    }
                }));
            }
            gate.countDown();
            int saved = 0;
            for (Future<Boolean> result : results) if (result.get(10, TimeUnit.SECONDS)) saved++;
            assertThat(saved).isOne();
            var list = records.listFor(owner);
            assertThat(list).hasSize(100);
            records.deleteFor(owner, list.get(0).getId());
            assertThat(records.saveFor(owner, game)).isNotNull();
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(5, TimeUnit.SECONDS);
            records.lambdaUpdate().eq(GameRecord::getUserId, owner.getId()).remove();
            users.removeById(owner.getId());
        }
    }

    @Test
    void recordsAreNewestFirstAndBoardIsNotFetchedForTheList() {
        PlayerPrincipal player = account("A", "USER");
        for (long time : new long[]{100, 300, 200}) {
            GameRecord record = new GameRecord("a large board would be here", "black", time);
            record.setUserId(player.getId());
            records.save(record);
        }
        assertThat(records.listFor(player)).extracting(GameRecord::getSaveTime)
            .containsExactly(300L, 200L, 100L);
        assertThat(records.listFor(player)).allMatch(record -> record.getBoardState() == null);
    }

    @Test
    void corruptOrUnownedRecordDoesNotReplaceTheGame() throws Exception {
        PlayerPrincipal player = account("A", "USER");
        GameState game = games.current(player.getId());
        GameRecord record = new GameRecord("broken", "black", 1L);
        records.save(record);
        mvc.perform(post("/game/load/" + record.getId()).with(user(player)).with(csrf())
            .param("version", game.getVersion())).andExpect(status().isNotFound());
        record.setUserId(player.getId());
        records.updateById(record);
        mvc.perform(post("/game/load/" + record.getId()).with(user(player)).with(csrf())
            .param("version", game.getVersion())).andExpect(status().isBadRequest());
        assertThat(games.current(player.getId())).isSameAs(game);
    }
}
