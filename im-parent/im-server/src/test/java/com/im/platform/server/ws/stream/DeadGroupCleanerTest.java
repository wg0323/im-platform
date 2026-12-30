package com.im.platform.server.ws.stream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 死消费组候选判断测试。
 */
class DeadGroupCleanerTest {

    @Test
    void should_clean_when_groupBelongsToOtherInstance() {
        assertTrue(DeadGroupCleaner.shouldClean("gw-app1", "gw-app2"));
    }

    @Test
    void should_notClean_when_groupBelongsToCurrentInstance() {
        assertFalse(DeadGroupCleaner.shouldClean("gw-app2", "gw-app2"));
    }

    @Test
    void should_notClean_when_groupNameHasNoGatewayPrefix() {
        assertFalse(DeadGroupCleaner.shouldClean("other-group", "gw-app2"));
    }
}
