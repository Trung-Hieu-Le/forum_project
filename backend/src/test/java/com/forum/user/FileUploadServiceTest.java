package com.forum.user;

import com.forum.shared.error.ValidationException;
import com.forum.support.TestProperties;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FileUploadServiceTest {

    private static final byte[] WEBP_HEADER = new byte[] {
        'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'
    };
    private static final byte[] JPEG_HEADER = new byte[] {
        (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10
    };

    @TempDir
    Path tempDir;

    @Mock
    private UserRepository userRepository;

    private FileUploadService fileUploadService;
    private User user;

    @BeforeEach
    void setUp() {
        fileUploadService = new FileUploadService(
            TestProperties.appWithUploadDir(tempDir.toString()),
            userRepository
        );
        user = new User("testuser", "test@example.com", "secret", UserRole.USER);
        user.setId(42L);
    }

    private static byte[] pngBytes(int width, int height) throws IOException {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", bos);
        return bos.toByteArray();
    }

    @Test
    void uploadAvatar_reencodesToSquareJpeg() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", pngBytes(600, 300));
        when(userRepository.findById(42L)).thenReturn(Optional.of(user));

        String avatarPath = fileUploadService.uploadAvatar(file, 42L);

        assertThat(avatarPath).startsWith("/uploads/avatars/").endsWith(".jpg");
        BufferedImage stored = ImageIO.read(
            tempDir.resolve("avatars").resolve(avatarPath.substring("/uploads/avatars/".length())).toFile());
        assertThat(stored.getWidth()).isEqualTo(256);
        assertThat(stored.getHeight()).isEqualTo(256);
    }

    @Test
    void uploadAvatar_keepsWebpAsIs() {
        MockMultipartFile file = new MockMultipartFile("file", "avatar.webp", "image/webp", WEBP_HEADER);
        when(userRepository.findById(42L)).thenReturn(Optional.of(user));

        assertThat(fileUploadService.uploadAvatar(file, 42L)).endsWith(".webp");
    }

    @Test
    void uploadAvatar_rejectsCorruptImageWithValidHeader() {
        byte[] corrupt = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 1};
        MockMultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", corrupt);
        when(userRepository.findById(42L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> fileUploadService.uploadAvatar(file, 42L))
            .isInstanceOf(ValidationException.class);
    }

    @Test
    void uploadAvatar_storesFileAndUpdatesUser() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", pngBytes(64, 64));
        when(userRepository.findById(42L)).thenReturn(Optional.of(user));

        String avatarPath = fileUploadService.uploadAvatar(file, 42L);

        assertThat(avatarPath).startsWith("/uploads/avatars/");
        assertThat(user.getAvatar()).isEqualTo(avatarPath);
        verify(userRepository).save(user);
    }

    @Test
    void uploadAvatar_rejectsInvalidDeclaredType() {
        MockMultipartFile file = new MockMultipartFile(
            "file",
            "avatar.gif",
            "image/gif",
            WEBP_HEADER
        );

        assertThatThrownBy(() -> fileUploadService.uploadAvatar(file, 42L))
            .isInstanceOf(ValidationException.class);
    }

    @Test
    void uploadAvatar_rejectsMismatchedMagicBytes() {
        MockMultipartFile file = new MockMultipartFile(
            "file",
            "avatar.png",
            "image/png",
            JPEG_HEADER
        );

        assertThatThrownBy(() -> fileUploadService.uploadAvatar(file, 42L))
            .isInstanceOf(ValidationException.class);
    }

    @Test
    void uploadAvatar_rejectsEmptyFile() {
        MockMultipartFile file = new MockMultipartFile(
            "file",
            "avatar.png",
            "image/png",
            new byte[0]
        );

        assertThatThrownBy(() -> fileUploadService.uploadAvatar(file, 42L))
            .isInstanceOf(ValidationException.class);
    }
}
