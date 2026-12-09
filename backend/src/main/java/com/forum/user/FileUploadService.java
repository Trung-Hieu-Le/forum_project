package com.forum.user;

import com.forum.shared.config.AppProperties;
import com.forum.shared.error.ValidationException;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Iterator;
import java.util.Set;
import java.util.UUID;

@Service
@Slf4j
class FileUploadService {

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
        "image/jpeg",
        "image/png",
        "image/webp"
    );
    private static final String AVATAR_PUBLIC_PREFIX = "/uploads/avatars/";
    private static final int MAX_AVATAR_BYTES = 2 * 1024 * 1024;
    private static final int AVATAR_SIZE = 256;
    private static final long MAX_AVATAR_PIXELS = 25_000_000L;

    private final Path uploadRoot;
    private final UserRepository userRepository;

    public FileUploadService(
        AppProperties properties,
        UserRepository userRepository
    ) {
        this.uploadRoot = Paths.get(properties.upload().dir()).toAbsolutePath().normalize();
        this.userRepository = userRepository;
    }

    @CacheEvict(value = {"threadFeed", "threadDetail"}, allEntries = true)
    @Transactional
    public String uploadAvatar(MultipartFile file, Long userId) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException("upload.file.empty");
        }

        if (file.getSize() > MAX_AVATAR_BYTES) {
            throw new ValidationException("upload.file.tooLarge");
        }

        String declaredType = file.getContentType();
        if (declaredType == null || !ALLOWED_CONTENT_TYPES.contains(declaredType)) {
            throw new ValidationException("upload.file.invalidType");
        }

        String detectedType = detectImageContentType(file);
        if (detectedType == null || !detectedType.equals(declaredType)) {
            throw new ValidationException("upload.file.invalidType");
        }

        var user = userRepository.findById(userId)
            .orElseThrow(() -> new ValidationException("user.notFound"));
        String previousAvatar = user.getAvatar();

        // WebP has no JDK decoder: keep as-is. Others are re-encoded (strips EXIF/hidden payload, shrinks size).
        boolean passthrough = "image/webp".equals(detectedType);
        byte[] data = passthrough ? readBytes(file) : normalizeAvatar(file);
        String filename = UUID.randomUUID() + (passthrough ? ".webp" : ".jpg");
        Path avatarDir = uploadRoot.resolve("avatars");
        Path target = avatarDir.resolve(filename).normalize();
        if (!target.startsWith(avatarDir)) {
            throw new ValidationException("upload.file.invalid");
        }

        try {
            Files.createDirectories(avatarDir);
            Files.write(target, data);
        } catch (IOException e) {
            log.error("Failed to store avatar for userId={}", userId, e);
            throw new ValidationException("upload.file.failed");
        }

        String publicPath = AVATAR_PUBLIC_PREFIX + filename;
        user.setAvatar(publicPath);
        userRepository.save(user);

        // Commit: drop the previous file. Rollback: drop the new file to avoid orphans.
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                public void afterCompletion(int status) {
                    deleteAvatarFile(status == STATUS_COMMITTED ? previousAvatar : publicPath);
                }
            });
        } else {
            deleteAvatarFile(previousAvatar);
        }

        return publicPath;
    }

    private byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new ValidationException("upload.file.failed");
        }
    }

    /** Decode, center-crop to a square, resize to AVATAR_SIZE and re-encode as JPEG. */
    private byte[] normalizeAvatar(MultipartFile file) {
        try (InputStream in = file.getInputStream();
             ImageInputStream iis = ImageIO.createImageInputStream(in)) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                throw new ValidationException("upload.file.invalidType");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                // Reject decompression bombs before allocating the raster
                if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_AVATAR_PIXELS) {
                    throw new ValidationException("upload.file.tooLarge");
                }
                BufferedImage src = reader.read(0);

                int side = Math.min(src.getWidth(), src.getHeight());
                BufferedImage square = src.getSubimage(
                    (src.getWidth() - side) / 2, (src.getHeight() - side) / 2, side, side);

                BufferedImage out = new BufferedImage(AVATAR_SIZE, AVATAR_SIZE, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = out.createGraphics();
                try {
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                    g.drawImage(square, 0, 0, AVATAR_SIZE, AVATAR_SIZE, Color.WHITE, null);
                } finally {
                    g.dispose();
                }

                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                if (!ImageIO.write(out, "jpg", bos)) {
                    throw new ValidationException("upload.file.failed");
                }
                return bos.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof ValidationException ve) {
                throw ve;
            }
            log.warn("Failed to process avatar image", e);
            throw new ValidationException("upload.file.invalid");
        }
    }

    private String detectImageContentType(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            byte[] header = in.readNBytes(12);
            if (header.length < 3) {
                return null;
            }
            // JPEG: FF D8 FF
            if (header[0] == (byte) 0xFF && header[1] == (byte) 0xD8 && header[2] == (byte) 0xFF) {
                return "image/jpeg";
            }
            // PNG: 89 50 4E 47 0D 0A 1A 0A
            if (header.length >= 8
                && header[0] == (byte) 0x89
                && header[1] == 0x50
                && header[2] == 0x4E
                && header[3] == 0x47
                && header[4] == 0x0D
                && header[5] == 0x0A
                && header[6] == 0x1A
                && header[7] == 0x0A) {
                return "image/png";
            }
            // WebP: RIFF....WEBP
            if (header.length >= 12
                && header[0] == 'R'
                && header[1] == 'I'
                && header[2] == 'F'
                && header[3] == 'F'
                && header[8] == 'W'
                && header[9] == 'E'
                && header[10] == 'B'
                && header[11] == 'P') {
                return "image/webp";
            }
            return null;
        } catch (IOException e) {
            log.warn("Failed to read file header for MIME detection", e);
            return null;
        }
    }

    private void deleteAvatarFile(String avatarPath) {
        if (!StringUtils.hasText(avatarPath) || !avatarPath.startsWith(AVATAR_PUBLIC_PREFIX)) {
            return;
        }
        String filename = avatarPath.substring(AVATAR_PUBLIC_PREFIX.length());
        if (filename.contains("..") || filename.contains("/") || filename.contains("\\")) {
            log.warn("Skip deleting suspicious avatar path: {}", avatarPath);
            return;
        }
        Path avatarDir = uploadRoot.resolve("avatars");
        Path previous = avatarDir.resolve(filename).normalize();
        if (!previous.startsWith(avatarDir)) {
            log.warn("Skip deleting path outside avatar dir: {}", previous);
            return;
        }
        try {
            Files.deleteIfExists(previous);
        } catch (IOException e) {
            log.warn("Failed to delete previous avatar: {}", previous, e);
        }
    }
}
