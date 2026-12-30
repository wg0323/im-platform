package com.im.platform.server.ws.netty;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.im.platform.common.exception.ErrorCode;
import com.im.platform.common.response.Result;
import com.im.platform.framework.security.AuthPrincipal;
import com.im.platform.framework.token.TokenException;
import com.im.platform.framework.token.TokenFailure;
import com.im.platform.framework.token.TokenService;
import com.im.platform.server.ws.metrics.WsMetrics;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.util.ReferenceCountUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;

import java.nio.charset.StandardCharsets;

/**
 * 握手鉴权：校验 access token 的签名、有效期、用户级版本与设备会话撤销状态。
 */
@Slf4j
@RequiredArgsConstructor
public class WsAuthHandler extends ChannelInboundHandlerAdapter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final TokenService tokenService;
    private final ObjectMapper objectMapper;
    private final WsMetrics wsMetrics;

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (!(msg instanceof FullHttpRequest request)) {
            ctx.fireChannelRead(msg);
            return;
        }
        String header = request.headers().get(HttpHeaderNames.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            reject(ctx, request, HttpResponseStatus.UNAUTHORIZED, "缺少 Authorization 头",
                    WsMetrics.REASON_MISSING_TOKEN);
            return;
        }
        try {
            AuthPrincipal principal = tokenService.verifyAccess(header.substring(BEARER_PREFIX.length()));
            ctx.channel().attr(ChannelAttributes.USER_ID).set(principal.userId());
        } catch (TokenException e) {
            String reason = e.getFailure() == TokenFailure.SESSION_REVOKED
                    ? WsMetrics.REASON_SESSION_REVOKED : WsMetrics.REASON_TOKEN_INVALID;
            reject(ctx, request, HttpResponseStatus.UNAUTHORIZED, e.getMessage(), reason);
            return;
        } catch (DataAccessException e) {
            log.error("WS 鉴权状态依赖不可用", e);
            reject(ctx, request, HttpResponseStatus.SERVICE_UNAVAILABLE, "认证服务暂不可用",
                    WsMetrics.REASON_DEPENDENCY_UNAVAILABLE);
            return;
        }
        ctx.pipeline().remove(this);
        ctx.fireChannelRead(msg);
    }

    private void reject(ChannelHandlerContext ctx, FullHttpRequest request, HttpResponseStatus status,
                        String message, String metricReason) {
        wsMetrics.recordHandshakeFailure(metricReason);
        ReferenceCountUtil.release(request);
        byte[] body;
        try {
            body = objectMapper.writeValueAsString(Result.fail(ErrorCode.UNAUTHORIZED.getCode(), message))
                    .getBytes(StandardCharsets.UTF_8);
        } catch (JsonProcessingException e) {
            log.error("WS 鉴权失败响应序列化失败", e);
            body = new byte[0];
        }
        FullHttpResponse response = new DefaultFullHttpResponse(
                HttpVersion.HTTP_1_1, status, Unpooled.wrappedBuffer(body));
        response.headers().set(HttpHeaderNames.CONTENT_TYPE, "application/json;charset=UTF-8");
        response.headers().setInt(HttpHeaderNames.CONTENT_LENGTH, body.length);
        ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
    }
}
