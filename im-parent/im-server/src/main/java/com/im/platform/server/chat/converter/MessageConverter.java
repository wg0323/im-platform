package com.im.platform.server.chat.converter;

import com.im.platform.common.util.BeanUtils;
import com.im.platform.server.chat.entity.Message;
import com.im.platform.server.chat.vo.MessageVO;

/**
 * 消息对象转换。
 */
public final class MessageConverter {

    private MessageConverter() {
    }

    public static MessageVO toVO(Message message) {
        return BeanUtils.toBean(message, MessageVO.class);
    }
}
