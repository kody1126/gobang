package com.example.demo.controller;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import com.example.demo.game.GameState;
import com.example.demo.service.GameMessageService;

import lombok.RequiredArgsConstructor;

@Controller
@RequiredArgsConstructor
public class SpectateController {
    private final GameMessageService spectators;

    @GetMapping("/spectate")
    public String spectate() {
        return "spectate";
    }

    @GetMapping("/api/game-state")
    @ResponseBody
    public ResponseEntity<GameState> state(@RequestParam UUID room) {
        GameState game = spectators.get(room);
        if (game == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok().eTag(game.getVersion()).body(game);
    }
}
