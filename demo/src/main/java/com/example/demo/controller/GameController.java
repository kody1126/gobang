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
import com.example.demo.service.GameStateService;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

import lombok.RequiredArgsConstructor;

@Controller
@RequiredArgsConstructor
public class GameController {
    private final GameStateService games;
    public record CurrentGame(@JsonUnwrapped GameState game, boolean shared) {}

    @GetMapping({"/startgame", "/WZQ.html"})
    public String showGamePage() {
        return "wuziqi";
    }

    @GetMapping("/game/current")
    @ResponseBody
    public CurrentGame current(@AuthenticationPrincipal PlayerPrincipal user) {
        GameState game = games.current(user.getId());
        return new CurrentGame(game, games.isShared(game));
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
                           @RequestParam(defaultValue = "true") boolean closeShared,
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
