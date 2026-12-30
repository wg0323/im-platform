package com.im.platform.client;

import java.util.List;

/**
 * 游标分页结果。
 *
 * @param <T> 元素类型
 */
public class ImPage<T> {

    private List<T> items;
    private Long nextCursor;

    public List<T> getItems() {
        return items;
    }

    public void setItems(List<T> items) {
        this.items = items;
    }

    public Long getNextCursor() {
        return nextCursor;
    }

    public void setNextCursor(Long nextCursor) {
        this.nextCursor = nextCursor;
    }
}
