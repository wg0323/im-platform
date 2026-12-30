package com.im.platform.server.media.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.im.platform.common.exception.BizException;
import com.im.platform.common.exception.ErrorCode;
import com.im.platform.framework.storage.FileStorageService;
import com.im.platform.server.media.entity.MediaFile;
import com.im.platform.server.media.mapper.MediaFileMapper;
import com.im.platform.server.media.service.ConversationAccessChecker;
import com.im.platform.server.media.service.MediaService;
import com.im.platform.server.media.vo.MediaDownload;
import com.im.platform.server.media.vo.MediaVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 媒体上传与下载。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MediaServiceImpl extends ServiceImpl<MediaFileMapper, MediaFile> implements MediaService {

    private static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    private static final int MAX_VOICE_DURATION_MS = 60_000;
    private static final String TYPE_IMAGE = "image";
    private static final String TYPE_VOICE = "voice";
    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png");
    private static final Set<String> AUDIO_TYPES =
            Set.of("audio/mp4", "audio/x-m4a", "audio/m4a", "audio/aac", "audio/mpeg");
    private static final DateTimeFormatter DATE_PATH = DateTimeFormatter.ofPattern("yyyy/MM/dd");

    private final FileStorageService fileStorageService;
    private final ConversationAccessChecker conversationAccessChecker;

    @Override
    public MediaVO upload(MultipartFile file, String type, Long uploaderId,
                          Long conversationId, Integer durationMs) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_INVALID, "文件不能为空");
        }
        String contentType = StringUtils.hasText(file.getContentType())
                ? file.getContentType() : "application/octet-stream";
        String mediaType = resolveMediaType(type, contentType);
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new BizException(ErrorCode.FILE_TOO_LARGE, "文件大小不能超过 10 MB");
        }
        if (TYPE_VOICE.equals(mediaType)) {
            validateVoice(durationMs, conversationId, uploaderId);
        } else if (conversationId != null && !conversationAccessChecker.isMember(uploaderId, conversationId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "不是该会话成员");
        }

        int width = 0;
        int height = 0;
        int recordDurationMs = 0;
        if (TYPE_IMAGE.equals(mediaType)) {
            int[] size = readImageSize(file);
            width = size[0];
            height = size[1];
        } else {
            recordDurationMs = durationMs;
        }

        String objectKey = buildObjectKey(file.getOriginalFilename(), contentType);
        try (InputStream inputStream = file.getInputStream()) {
            fileStorageService.putObject(objectKey, inputStream, file.getSize(), contentType);
        } catch (IOException e) {
            log.error("读取上传文件失败", e);
            throw new BizException(ErrorCode.SYSTEM_ERROR, "文件上传失败");
        }

        MediaFile mediaFile = new MediaFile();
        mediaFile.setConversationId(conversationId);
        mediaFile.setFileKey(objectKey);
        mediaFile.setOriginalName(defaultFileName(file.getOriginalFilename()));
        mediaFile.setMimeType(contentType);
        mediaFile.setSizeBytes(file.getSize());
        mediaFile.setDurationMs(recordDurationMs);
        mediaFile.setWidth(width);
        mediaFile.setHeight(height);
        mediaFile.setUploaderId(uploaderId);
        save(mediaFile);
        return toVO(mediaFile);
    }

    @Override
    public MediaFile requireFile(Long fileId) {
        MediaFile mediaFile = fileId == null ? null : getById(fileId);
        if (mediaFile == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "文件不存在");
        }
        return mediaFile;
    }

    @Override
    public MediaDownload download(Long fileId, Long currentUserId, long offset, long length) {
        MediaFile mediaFile = requireFile(fileId);
        if (!canAccess(mediaFile, currentUserId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权访问该媒体文件");
        }
        long total = mediaFile.getSizeBytes();
        if (offset < 0 || length <= 0 || offset >= total || offset + length > total) {
            throw new BizException(ErrorCode.PARAM_INVALID, "下载范围非法");
        }
        return new MediaDownload(fileStorageService.getObject(mediaFile.getFileKey(), offset, length),
                mediaFile.getOriginalName(), mediaFile.getMimeType(), total);
    }

    @Override
    public MediaFile requireOwned(Long fileId, Long userId) {
        MediaFile mediaFile = fileId == null ? null : getById(fileId);
        if (mediaFile == null || !Objects.equals(mediaFile.getUploaderId(), userId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "媒体文件不存在或不属于当前用户");
        }
        return mediaFile;
    }

    @Override
    public boolean existsOwned(Long fileId, Long userId) {
        MediaFile mediaFile = fileId == null ? null : getById(fileId);
        return mediaFile != null && Objects.equals(mediaFile.getUploaderId(), userId);
    }

    private void validateVoice(Integer durationMs, Long conversationId, Long uploaderId) {
        if (durationMs == null || durationMs < 0 || durationMs > MAX_VOICE_DURATION_MS) {
            throw new BizException(ErrorCode.PARAM_INVALID, "语音时长需在 0~60000 毫秒之间");
        }
        if (conversationId == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "语音消息必须指定会话");
        }
        if (!conversationAccessChecker.isMember(uploaderId, conversationId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "不是该会话成员");
        }
    }

    private boolean canAccess(MediaFile mediaFile, Long currentUserId) {
        if (Objects.equals(mediaFile.getUploaderId(), currentUserId)) {
            return true;
        }
        return mediaFile.getConversationId() != null
                && conversationAccessChecker.isMember(currentUserId, mediaFile.getConversationId());
    }

    private int[] readImageSize(MultipartFile file) {
        try (InputStream inputStream = file.getInputStream()) {
            BufferedImage image = ImageIO.read(inputStream);
            if (image == null) {
                throw new BizException(ErrorCode.FILE_TYPE_NOT_ALLOWED, "图片内容无法解析");
            }
            return new int[]{image.getWidth(), image.getHeight()};
        } catch (IOException e) {
            log.warn("图片解析失败 fileName={}", file.getOriginalFilename(), e);
            throw new BizException(ErrorCode.FILE_TYPE_NOT_ALLOWED, "图片内容无法解析");
        }
    }

    private String resolveMediaType(String type, String contentType) {
        if (StringUtils.hasText(type)) {
            if (!TYPE_IMAGE.equals(type) && !TYPE_VOICE.equals(type)) {
                throw new BizException(ErrorCode.PARAM_INVALID, "媒体类型仅支持 image 或 voice");
            }
            boolean matched = TYPE_IMAGE.equals(type)
                    ? IMAGE_TYPES.contains(contentType) : AUDIO_TYPES.contains(contentType);
            if (!matched) {
                throw new BizException(ErrorCode.FILE_TYPE_NOT_ALLOWED);
            }
            return type;
        }
        if (IMAGE_TYPES.contains(contentType)) {
            return TYPE_IMAGE;
        }
        if (AUDIO_TYPES.contains(contentType)) {
            return TYPE_VOICE;
        }
        throw new BizException(ErrorCode.FILE_TYPE_NOT_ALLOWED);
    }

    private String buildObjectKey(String originalName, String contentType) {
        String extension = StringUtils.getFilenameExtension(originalName);
        if (!StringUtils.hasText(extension)) {
            extension = switch (contentType) {
                case "image/jpeg" -> "jpg";
                case "image/png" -> "png";
                case "audio/mp4", "audio/x-m4a", "audio/m4a" -> "m4a";
                case "audio/aac" -> "aac";
                case "audio/mpeg" -> "mp3";
                default -> "bin";
            };
        }
        extension = extension.toLowerCase(Locale.ROOT);
        return LocalDate.now().format(DATE_PATH) + "/"
                + UUID.randomUUID().toString().replace("-", "") + "." + extension;
    }

    private String defaultFileName(String originalName) {
        return StringUtils.hasText(originalName) ? originalName : "file";
    }

    private MediaVO toVO(MediaFile mediaFile) {
        return MediaVO.builder()
                .id(mediaFile.getId())
                .fileName(mediaFile.getOriginalName())
                .mimeType(mediaFile.getMimeType())
                .sizeBytes(mediaFile.getSizeBytes().intValue())
                .url("/api/media/" + mediaFile.getId())
                .durationMs(mediaFile.getDurationMs())
                .width(mediaFile.getWidth())
                .height(mediaFile.getHeight())
                .build();
    }
}
