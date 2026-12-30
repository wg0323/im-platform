package com.im.platform.client;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * im-client-java 配置。
 */
public class ImClientProperties {

    /** Internal 接口地址列表，按顺序故障转移。 */
    private List<String> internalEndpoints = new ArrayList<>();

    /** Internal 鉴权令牌。 */
    private String internalToken = "";

    /** 单次请求超时。 */
    private Duration timeout = Duration.ofSeconds(5);

    public List<String> getInternalEndpoints() {
        return internalEndpoints;
    }

    public void setInternalEndpoints(List<String> internalEndpoints) {
        this.internalEndpoints = internalEndpoints;
    }

    public String getInternalToken() {
        return internalToken;
    }

    public void setInternalToken(String internalToken) {
        this.internalToken = internalToken;
    }

    public Duration getTimeout() {
        return timeout;
    }

    public void setTimeout(Duration timeout) {
        this.timeout = timeout;
    }
}
