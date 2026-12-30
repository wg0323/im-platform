package com.im.platform.server.webhook.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.im.platform.server.webhook.entity.OutboxEvent;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Webhook outbox Mapper。
 */
@Mapper
public interface OutboxMapper extends BaseMapper<OutboxEvent> {

    @Select("SELECT id, event_id, event_type, payload, status, retry_count, next_retry_at, create_time "
            + "FROM im_event_outbox "
            + "WHERE status IN ('PENDING', 'RETRY') AND next_retry_at <= NOW(3) "
            + "ORDER BY id LIMIT #{limit} FOR UPDATE SKIP LOCKED")
    List<OutboxEvent> claimBatch(@Param("limit") int limit);

    @Update("UPDATE im_event_outbox SET status = #{status} WHERE id = #{id}")
    int updateStatus(@Param("id") Long id, @Param("status") String status);

    @Update("UPDATE im_event_outbox SET status = #{status}, retry_count = #{retryCount}, "
            + "next_retry_at = #{nextRetryAt} WHERE id = #{id}")
    int updateRetry(@Param("id") Long id, @Param("status") String status,
                    @Param("retryCount") int retryCount,
                    @Param("nextRetryAt") LocalDateTime nextRetryAt);

    @Select("SELECT COUNT(*) FROM im_event_outbox WHERE status IN ('PENDING', 'RETRY')")
    long countPending();

    @Delete("DELETE FROM im_event_outbox WHERE status = 'SENT' AND create_time < #{before}")
    int deleteSentBefore(@Param("before") LocalDateTime before);
}
