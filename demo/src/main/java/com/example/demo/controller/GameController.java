package com.example.demo.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import com.example.demo.game.GameState;
import com.example.demo.game.Point;
import com.example.demo.security.PlayerPrincipal;
import com.example.demo.service.GameRecordService;
import com.example.demo.service.GameStateService;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

import lombok.RequiredArgsConstructor;

@Controller
@RequiredArgsConstructor
public class GameController {
    private final GameStateService games;
    private final GameRecordService records;

    public record CurrentGame(@JsonUnwrapped GameState game, boolean shared, boolean saved) {}

    @GetMapping({"/startgame", "/WZQ.html"})
    public String showGamePage() {
        return "wuziqi";
    }

    @GetMapping("/game/current")
    @ResponseBody
    public CurrentGame current(@AuthenticationPrincipal PlayerPrincipal user) {
        var match = games.currentMatch(user.getId());
        boolean saved = match.savedRecordId() != null && records.existsFor(user, match.savedRecordId());
        return new CurrentGame(match.game(), games.isShared(match.game()), saved);
    }

    @PostMapping("/move")
    @ResponseBody
    public GameState move(@AuthenticationPrincipal PlayerPrincipal user,
                          @RequestParam int x, @RequestParam int y, @RequestParam String player,
                          @RequestParam String version) {
        return games.play(user.getId(), version, new Point(x, y), player);
    }

    @PostMapping("/reset")
    @ResponseBody
    public GameState reset(@AuthenticationPrincipal PlayerPrincipal user, @RequestParam boolean aiMode,
                           @RequestParam(defaultValue = "false") boolean closeShared,
                           @RequestParam String version) {
        return games.replace(user.getId(), version, GameState.start(aiMode), closeShared);
    }

    @PostMapping("/game/share")
    @ResponseBody
    public GameState share(@AuthenticationPrincipal PlayerPrincipal user, @RequestParam String version) {
        return games.share(user.getId(), version);
    }

    @PostMapping("/game/unshare")
    @ResponseBody
    public GameState unshare(@AuthenticationPrincipal PlayerPrincipal user, @RequestParam String version) {
        return games.unshare(user.getId(), version);
    }
}
