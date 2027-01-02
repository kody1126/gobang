package com.example.demo.service;

import java.util.List;

import com.baomidou.mybatisplus.spring.service.IService;
import com.example.demo.game.GameState;
import com.example.demo.model.GameRecord;
import com.example.demo.security.PlayerPrincipal;

public interface GameRecordService extends IService<GameRecord> {
    List<GameRecord> getAllRecordsWithUsername();
    List<GameRecord> listFor(PlayerPrincipal user);
    Long saveFor(PlayerPrincipal user, GameState game);
    boolean existsFor(PlayerPrincipal user, Long id);
    GameState loadFor(PlayerPrincipal user, Long id);
    void deleteFor(PlayerPrincipal user, Long id);
}
