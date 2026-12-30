package com.im.platform.server.chat.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.im.platform.server.chat.entity.Message;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 消息 Mapper。
 */
@Mapper
public interface MessageMapper extends BaseMapper<Message> {

    @Select("SELECT DISTINCT conversation_id FROM im_message WHERE sender_id = #{userId}")
    List<Long> selectConversationIdsBySender(@Param("userId") Long userId);
}
