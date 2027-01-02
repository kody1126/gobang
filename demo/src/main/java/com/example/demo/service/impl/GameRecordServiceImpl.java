package com.example.demo.service.impl;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.example.demo.game.GameCodec;
import com.example.demo.game.GameState;
import com.example.demo.mapper.GameRecordMapper;
import com.example.demo.model.GameRecord;
import com.example.demo.security.PlayerPrincipal;
import com.example.demo.service.GameRecordService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class GameRecordServiceImpl extends ServiceImpl<GameRecordMapper, GameRecord> implements GameRecordService {
    private static final long MAX_RECORDS_PER_USER = 100;

    private final GameCodec codec;

    @Override
    public List<GameRecord> getAllRecordsWithUsername() {
        return baseMapper.summaries(null);
    }

    @Override
    public List<GameRecord> listFor(PlayerPrincipal user) {
        return user.isAdmin() ? getAllRecordsWithUsername() : baseMapper.summaries(user.getId());
    }

    @Override
    @Transactional
    public Long saveFor(PlayerPrincipal user, GameState game) {
        if (baseMapper.lockOwner(user.getId()) == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "账号已变更，请重新登录");
        }
        if (lambdaQuery().eq(GameRecord::getUserId, user.getId()).count() >= MAX_RECORDS_PER_USER) {
            throw new IllegalArgumentException("最多保存 " + MAX_RECORDS_PER_USER + " 份棋局，请先删除旧存档");
        }
        GameRecord record = new GameRecord(codec.encode(game), game.getCurrentPlayer(), System.currentTimeMillis());
        record.setUserId(user.getId());
        if (!save(record)) throw new IllegalStateException("保存失败");
        return record.getId();
    }

    @Override
    public boolean existsFor(PlayerPrincipal user, Long id) {
        return lambdaQuery().eq(GameRecord::getId, id)
            .eq(!user.isAdmin(), GameRecord::getUserId, user.getId()).exists();
    }

    @Override
    public GameState loadFor(PlayerPrincipal user, Long id) {
        GameRecord record = getById(id);
        if (record == null || (!user.isAdmin() && !user.getId().equals(record.getUserId()))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "存档不存在或无权访问");
        }
        return codec.decode(record.getBoardState(), record.getCurrentPlayer());
    }

    @Override
    public void deleteFor(PlayerPrincipal user, Long id) {
        boolean removed = lambdaUpdate().eq(GameRecord::getId, id)
            .eq(!user.isAdmin(), GameRecord::getUserId, user.getId()).remove();
        if (!removed) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "存档不存在或无权访问");
    }
}
