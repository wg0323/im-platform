package com.im.platform.common.response;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/**
 * 游标分页结果。
 *
 * @param <T> 元素类型
 */
@Data
@AllArgsConstructor
public class CursorPage<T> {

    /** 当前页元素。 */
    private List<T> items;

    /** 下一页游标，无更多数据时为 null。 */
    private Long nextCursor;
}
