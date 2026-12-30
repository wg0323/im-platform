package com.im.platform.server.media.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.im.platform.server.media.entity.MediaFile;
import com.im.platform.server.media.vo.MediaDownload;
import com.im.platform.server.media.vo.MediaVO;
import org.springframework.web.multipart.MultipartFile;

/**
 * 媒体服务。
 */
public interface MediaService extends IService<MediaFile> {

    /**
     * 上传图片或语音。
     *
     * @param file           文件
     * @param type           媒体类型：image 或 voice；不传按 MIME 推断
     * @param uploaderId     上传者用户 ID
     * @param conversationId 所属会话 ID；聊天媒体必传，群头像可空
     * @param durationMs     语音时长（毫秒），语音必传
     * @return 媒体信息
     */
    MediaVO upload(MultipartFile file, String type, Long uploaderId,
                   Long conversationId, Integer durationMs);

    MediaFile requireFile(Long fileId);

    /**
     * 下载媒体；仅上传者或所属会话成员可访问。
     *
     * @param fileId        媒体 ID
     * @param currentUserId 当前用户 ID
     * @param offset        起始偏移
     * @param length        读取长度
     * @return 下载数据
     */
    MediaDownload download(Long fileId, Long currentUserId, long offset, long length);

    MediaFile requireOwned(Long fileId, Long userId);

    boolean existsOwned(Long fileId, Long userId);
}
