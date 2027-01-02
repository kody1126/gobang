package com.example.demo.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.demo.model.GameRecord;

@Mapper
public interface GameRecordMapper extends BaseMapper<GameRecord> {
    // 存档可能为空。锁定始终存在的账号行，让同一账号的保存请求按顺序检查名额。
    @Select("SELECT id FROM `user` WHERE id = #{userId} FOR UPDATE")
    Long lockOwner(@Param("userId") Long userId);

    // 列表只取摘要，打开存档时再查询棋盘和棋谱。
    @Select("""
        <script>
        SELECT g.id, g.user_id, g.save_time, g.current_player, u.username
        FROM game_record g LEFT JOIN `user` u ON u.id = g.user_id
        <if test="userId != null">WHERE g.user_id = #{userId}</if>
        ORDER BY g.save_time DESC, g.id DESC
        </script>
        """)
    List<GameRecord> summaries(@Param("userId") Long userId);
}
