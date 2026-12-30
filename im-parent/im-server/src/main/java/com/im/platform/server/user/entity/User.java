package com.im.platform.server.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.ToString;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 用户。
 */
@Data
@ToString
@TableName("im_user")
public class User implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 用户 ID（雪花）。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 业务系统用户标识（唯一）。 */
    private String externalUserId;

    /** 昵称。 */
    private String nickname;

    /** 头像 URL，由业务系统同步。 */
    private String avatarUrl;

    /** 个性签名。 */
    private String signature;

    /** 状态：0-正常，1-禁用。 */
    private Integer status;

    /** 逻辑删除：0-未删除，1-已删除。 */
    private Integer isDeleted;

    /** 创建时间。 */
    private LocalDateTime createTime;

    /** 更新时间。 */
    private LocalDateTime updateTime;
}
