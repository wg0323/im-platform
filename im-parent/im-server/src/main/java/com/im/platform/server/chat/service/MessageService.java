package com.im.platform.server.chat.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.im.platform.server.chat.dto.SendMessageRequest;
import com.im.platform.server.chat.entity.Message;
import com.im.platform.server.chat.vo.MessageVO;

import java.util.List;

/**
 * 消息服务。
 */
public interface MessageService extends IService<Message> {

    MessageVO send(Long senderId, SendMessageRequest request);

    MessageVO appendSystem(Long conversationId, String text);

    List<MessageVO> history(Long userId, Long conversationId, Long beforeSeq, int limit);

    List<MessageVO> sync(Long userId, Long conversationId, Long afterSeq, int limit);

    /**
     * 清理某用户发送的全部消息，并修复受影响会话的最后一条消息。
     *
     * @param userId 用户 ID
     */
    void purgeBySender(Long userId);
}
