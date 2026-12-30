package com.im.platform.server.chat.controller;

import com.im.platform.common.response.Result;
import com.im.platform.framework.idempotency.Idempotent;
import com.im.platform.framework.ratelimit.RateLimit;
import com.im.platform.framework.ratelimit.RateLimitScope;
import com.im.platform.framework.security.AuthPrincipal;
import com.im.platform.server.chat.dto.SendMessageRequest;
import com.im.platform.server.chat.service.MessageService;
import com.im.platform.server.chat.vo.MessageVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 消息接口。
 */
@Tag(name = "消息")
@RestController
@RequestMapping("/api/messages")
@RequiredArgsConstructor
public class MessageController {

    private final MessageService messageService;

    @Operation(summary = "发送消息")
    @ApiResponse(responseCode = "200", description = "发送成功；同一 clientMsgId 重发返回已存在消息")
    @Idempotent(scope = "message.send")
    @PostMapping
    @RateLimit(RateLimitScope.MESSAGE_SEND)
    public Result<MessageVO> send(
            @Parameter(description = "幂等键，8~128 位 [A-Za-z0-9_-]", required = true)
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Parameter(description = "请求体摘要，sha-256=:<base64>:", required = true)
            @RequestHeader(value = "Content-Digest", required = false) String contentDigest,
            @RequestBody @Valid SendMessageRequest request,
            @AuthenticationPrincipal AuthPrincipal authUser) {
        return Result.ok(messageService.send(authUser.userId(), request));
    }
}
