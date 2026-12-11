package com.company.cms.media;

import com.company.cms.auth.CmsPrincipal;
import com.company.cms.common.ApiException;
import com.company.cms.common.ErrorCode;
import com.company.cms.common.PageQuery;
import com.company.cms.common.UtcTime;
import com.company.cms.system.AuditLogService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 素材上传与删除：
 * - 文件头嗅探读取前 64 KB（兼容高 EXIF/ICC JPEG），不信任客户端扩展名与 MIME；
 * - 磁盘 I/O 在数据库事务外完成，避免大文件上传长时间占用 HikariCP 连接；
 * - 使用单一 UTC 时间戳对齐目录与 created_at，消除跨月末 404；提交失败自动清理孤儿文件。
 */
@Service
public class MediaService {

    private static final long IMAGE_MAX_BYTES = 5L * 1024 * 1024;
    private static final long VIDEO_MAX_BYTES = 50L * 1024 * 1024;
    private static final long MAX_PIXELS = 20_000_000L;
    private static final int HEADER_INSPECT_BYTES = 64 * 1024;

    private final MediaRepository repository;
    private final MediaRefRepository refRepository;
    private final AuditLogService audit;
    private final TransactionTemplate txTemplate;
    private final Path root;

    public MediaService(MediaRepository repository, MediaRefRepository refRepository,
                        AuditLogService audit, TransactionTemplate txTemplate,
                        @Value("${cms.media.root:./data/media}") String rootDir) {
        this.repository = repository;
        this.refRepository = refRepository;
        this.audit = audit;
        this.txTemplate = txTemplate;
        this.root = Paths.get(rootDir).toAbsolutePath().normalize();
    }

    public MediaItem upload(MultipartFile file, CmsPrincipal actor) {
        if (file == null || file.isEmpty()) {
            throw ApiException.validation("file", "请选择要上传的图片或视频");
        }

        ImageInspector.ImageInfo image = null;
        VideoInspector.VideoInfo video = null;
        try (InputStream in = file.getInputStream()) {
            byte[] head = in.readNBytes(HEADER_INSPECT_BYTES);
            try {
                image = ImageInspector.inspect(head);
            } catch (IOException notImage) {
                try {
                    video = VideoInspector.inspect(head);
                } catch (IOException notVideo) {
                    throw new ApiException(ErrorCode.UNSUPPORTED_MEDIA,
                            "仅支持 JPG、PNG、WebP 图片或 MP4、WebM 视频");
                }
            }
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.UNSUPPORTED_MEDIA, "文件读取失败");
        }

        String extension;
        String mimeType;
        String mediaType;
        int width = 0;
        int height = 0;
        Integer durationMs = null;

        if (image != null) {
            if (file.getSize() > IMAGE_MAX_BYTES) {
                throw new ApiException(ErrorCode.FILE_TOO_LARGE, "图片不能超过 5 MB");
            }
            if (image.width() < 1 || image.height() < 1) {
                throw new ApiException(ErrorCode.UNSUPPORTED_MEDIA, "图片尺寸无法识别");
            }
            if ((long) image.width() * image.height() > MAX_PIXELS) {
                throw new ApiException(ErrorCode.FILE_TOO_LARGE, "图片像素总数不能超过 2000 万");
            }
            extension = image.extension();
            mimeType = image.mimeType();
            mediaType = "IMAGE";
            width = image.width();
            height = image.height();
        } else {
            if (file.getSize() > VIDEO_MAX_BYTES) {
                throw new ApiException(ErrorCode.FILE_TOO_LARGE, "视频不能超过 50 MB");
            }
            extension = video.extension();
            mimeType = video.mimeType();
            mediaType = "VIDEO";
        }

        LocalDateTime createdAt = UtcTime.now();
        String storageKey = UUID.randomUUID().toString().replace("-", "") + "." + extension;
        Path target = resolvePath(createdAt.toLocalDate(), storageKey);
        try {
            Files.createDirectories(target.getParent());
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "素材保存失败，请重试");
        }

        final String finalExt = extension;
        final String finalMime = mimeType;
        final String finalType = mediaType;
        final int finalWidth = width;
        final int finalHeight = height;
        final Integer finalDuration = durationMs;
        final String originalName = safeName(file.getOriginalFilename());

        try {
            Long id = txTemplate.execute(status -> {
                long newId = repository.insert(storageKey, originalName, finalExt, finalMime, finalType,
                        file.getSize(), finalWidth, finalHeight, finalDuration, actor.id(), createdAt);
                audit.success(actor.id(), "MEDIA_UPLOAD", "MEDIA", newId,
                        finalType.equals("VIDEO")
                                ? "上传视频 " + finalExt + " " + humanSize(file.getSize())
                                : "上传图片 " + finalExt + " " + finalWidth + "x" + finalHeight);
                return newId;
            });
            if (id == null) {
                throw new ApiException(ErrorCode.INTERNAL_ERROR, "素材记录写入失败");
            }
            return new MediaItem(String.valueOf(id), originalName, finalMime, finalType,
                    finalWidth, finalHeight, finalDuration, file.getSize(), publicUrl(id),
                    createdAt.atOffset(ZoneOffset.UTC).toString(), false);
        } catch (RuntimeException | Error ex) {
            try {
                Files.deleteIfExists(target);
            } catch (IOException ignored) {
                // 尽最大努力清理落盘孤儿文件
            }
            throw ex;
        }
    }

    public record MediaPage(List<MediaItem> items, int page, int pageSize, long total) {
    }

    public MediaPage list(String keyword, Boolean referenced, String mediaType,
                          int page, int pageSize) {
        PageQuery pq = PageQuery.of(page, pageSize, 20);
        String type = null;
        if (mediaType != null && !mediaType.isBlank()) {
            type = mediaType.trim().toUpperCase(Locale.ROOT);
            if (!type.equals("IMAGE") && !type.equals("VIDEO")) {
                throw ApiException.validation("type", "素材类型只能是 IMAGE 或 VIDEO");
            }
        }
        List<MediaItem> items = repository.findPage(keyword, type, referenced, pq.offset(), pq.pageSize()).stream()
                .map(row -> itemView(row.media(), row.referenced()))
                .toList();
        return new MediaPage(items, pq.page(), pq.pageSize(),
                repository.count(keyword, type, referenced));
    }

    public MediaItem item(long id) {
        MediaRow media = require(id);
        return itemView(media, refRepository.existsByMedia(id));
    }

    private MediaItem itemView(MediaRow media, boolean referenced) {
        return new MediaItem(String.valueOf(media.id()), media.originalName(),
                media.mimeType(), media.mediaType(), media.width(), media.height(),
                media.durationMs(), media.byteSize(), publicUrl(media.id()),
                media.createdAt().atOffset(ZoneOffset.UTC).toString(), referenced);
    }

    @Transactional
    public void delete(long id, CmsPrincipal actor) {
        MediaRow media = repository.lockById(id)
                .orElseThrow(() -> ApiException.notFound("素材不存在"));
        if (refRepository.existsByMedia(id)) {
            throw new ApiException(ErrorCode.REFERENCED, "该素材仍被内容引用，请先解除引用");
        }
        repository.logicalDelete(id);
        audit.success(actor.id(), "MEDIA_DELETE", "MEDIA", id, "删除素材 " + media.originalName());
    }

    @Transactional
    public int batchDelete(List<Long> ids, CmsPrincipal actor) {
        if (ids == null || ids.isEmpty()) {
            throw ApiException.validation("ids", "请先选择要删除的未引用素材");
        }
        if (ids.size() > 200) {
            throw ApiException.validation("ids", "单次最多批量删除 200 个素材");
        }
        Set<Long> uniqueIds = new LinkedHashSet<>();
        for (Long id : ids) {
            if (id != null && id > 0) {
                uniqueIds.add(id);
            }
        }
        int deleted = 0;
        for (Long id : uniqueIds) {
            if (repository.lockById(id).isEmpty()) {
                continue;
            }
            if (refRepository.existsByMedia(id)) {
                continue;
            }
            deleted += repository.logicalDelete(id);
        }
        if (deleted > 0) {
            audit.success(actor.id(), "MEDIA_BATCH_DELETE", "MEDIA", 0L,
                    "批量删除未引用素材 " + deleted + " 项");
        }
        return deleted;
    }

    @Transactional
    public int cleanupUnreferenced(CmsPrincipal actor) {
        List<Long> ids = repository.findUnreferencedIds();
        int deleted = 0;
        for (Long id : ids) {
            if (repository.lockById(id).isEmpty()) {
                continue;
            }
            if (refRepository.existsByMedia(id)) {
                continue;
            }
            deleted += repository.logicalDelete(id);
        }
        if (deleted > 0) {
            audit.success(actor.id(), "MEDIA_CLEANUP", "MEDIA", 0L,
                    "一键清理未引用素材 " + deleted + " 项");
        }
        return deleted;
    }

    public StoredFile load(long id) {
        MediaRow media = repository.findById(id)
                .orElseThrow(() -> ApiException.notFound("素材不存在"));
        Path path = resolvePath(media.createdAt().toLocalDate(), media.storageKey());
        if (!Files.exists(path)) {
            throw ApiException.notFound("素材文件不存在");
        }
        return new StoredFile(path, media.mimeType(), media.originalName());
    }

    private Path resolvePath(LocalDate created, String storageKey) {
        Path resolved = root.resolve(String.valueOf(created.getYear()))
                .resolve(String.format("%02d", created.getMonthValue()))
                .resolve(storageKey)
                .normalize();
        if (!resolved.startsWith(root)) {
            throw ApiException.notFound("素材路径不合法");
        }
        return resolved;
    }

    public MediaRow require(long id) {
        return repository.findById(id).orElseThrow(() -> ApiException.notFound("素材不存在"));
    }

    public boolean isPublic(long id) {
        return repository.isPubliclyReferenced(id);
    }

    private String publicUrl(long id) {
        return "/api/public/media/" + id;
    }

    private String humanSize(long bytes) {
        return bytes >= 1024 * 1024
                ? String.format(Locale.ROOT, "%.1f MB", bytes / 1024.0 / 1024.0)
                : Math.round(bytes / 1024.0) + " KB";
    }

    private String safeName(String name) {
        if (name == null || name.isBlank()) {
            return "media";
        }
        String trimmed = name.replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_").trim();
        return trimmed.length() <= 200 ? trimmed : trimmed.substring(trimmed.length() - 200);
    }

    public record StoredFile(Path path, String mimeType, String originalName) {
    }
}
