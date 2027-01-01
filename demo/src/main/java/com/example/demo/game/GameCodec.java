package com.example.demo.game;

import static com.example.demo.game.GameRules.*;

import java.util.List;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@Component
public class GameCodec {
    // 老档只有二维数组，无法推断落子顺序。新档只保存已知的历史，不保存观战链接或胜负结论。
    private record SavedBoard(String[][] board, boolean aiMode, List<Point> history) {}

    private final ObjectMapper json;

    public GameCodec(ObjectMapper mapper) {
        json = mapper.copy()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT);
    }

    public String encode(GameState game) {
        try {
            return json.writeValueAsString(new SavedBoard(game.board(), game.aiMode(), game.history()));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("序列化棋局失败", e);
        }
    }

    public GameState decode(String data, String currentPlayer) {
        try {
            JsonNode node = json.readTree(data);
            GameState game = node.isArray()
                ? GameState.fromBoard(json.treeToValue(node, String[][].class), false)
                : replay(json.treeToValue(node, SavedBoard.class));
            if (!game.getCurrentPlayer().equals(currentPlayer)
                    || (game.aiMode() && !game.isGameOver() && WHITE.equals(currentPlayer))) {
                throw new IllegalArgumentException("存档回合错误");
            }
            return game;
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new IllegalArgumentException("存档数据不完整或不符合规则，当前棋局已保留", e);
        }
    }

    private GameState replay(SavedBoard saved) {
        if (saved == null || saved.history() == null) throw new IllegalArgumentException("缺少棋谱");
        String[][] initial = saved.board();
        int count = validateBoard(initial);
        List<Point> moves = saved.history();
        if (moves.size() > count) throw new IllegalArgumentException("棋谱过长");
        // 反推棋谱开始前的局面，再逐手回放以检查重复坐标、越界及胜后落子。
        for (int i = moves.size() - 1; i >= 0; i--) {
            Point p = moves.get(i);
            String expected = count-- % 2 == 0 ? WHITE : BLACK;
            if (p == null || !p.inBounds() || !expected.equals(initial[p.y()][p.x()])) {
                throw new IllegalArgumentException("棋谱与盘面不一致");
            }
            initial[p.y()][p.x()] = null;
        }
        GameState game = GameState.fromBoard(initial, saved.aiMode());
        for (Point p : moves) game = game.place(p);
        return game;
    }
}
