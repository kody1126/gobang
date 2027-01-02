package com.example.demo.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.demo.game.GameState;
import com.example.demo.model.GameRecord;
import com.example.demo.security.PlayerPrincipal;
import com.example.demo.service.GameRecordService;
import com.example.demo.service.GameStateService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/game")
@RequiredArgsConstructor
public class GameRecordController {
    private final GameRecordService records;
    private final GameStateService games;

    @PostMapping("/save")
    public Map<String, Long> save(@AuthenticationPrincipal PlayerPrincipal user, @RequestParam String version) {
        GameState game = games.forSave(user.getId(), version);
        Long id = records.saveFor(user, game);
        games.markSaved(user.getId(), version, id);
        return Map.of("id", id);
    }

    @GetMapping("/records")
    public List<GameRecord> list(@AuthenticationPrincipal PlayerPrincipal user) {
        return records.listFor(user);
    }

    @PostMapping("/load/{id}")
    public GameState load(@AuthenticationPrincipal PlayerPrincipal user, @PathVariable Long id,
                          @RequestParam(defaultValue = "false") boolean closeShared,
                          @RequestParam String version) {
        // 先查权限并完整校验存档，失败时不能清除正在进行的对局。
        GameState savedGame = records.loadFor(user, id);
        return games.replace(user.getId(), version, savedGame, closeShared, id);
    }

    @DeleteMapping("/delete/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal PlayerPrincipal user, @PathVariable Long id) {
        records.deleteFor(user, id);
    }
}
