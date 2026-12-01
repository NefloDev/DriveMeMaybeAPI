package neflo.dev.shared.application;

import neflo.dev.shared.exception.ImageStorageException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

class ImageStorageServiceTest {

    ImageStorageService underTest;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        underTest = new ImageStorageService();
        // Inject storage path via reflection
        var field = ImageStorageService.class.getDeclaredField("storageRoot");
        field.setAccessible(true);
        field.set(underTest, tempDir.toString());
    }

    @Test
    void should_storeValidWebP_andReturnUUID() {
        // Given: valid WebP file
        byte[] webpBytes = "RIFF....WEBP".getBytes(); // minimal WebP header
        MultipartFile file = new MockMultipartFile("file", "avatar.webp", "image/webp", webpBytes);

        // When
        String id = underTest.storeProfileImage(file);

        // Then
        assertThat(id).isNotNull();
        assertThat(UUID.fromString(id)).isNotNull(); // valid UUID
        Path stored = underTest.resolvePath(id);
        assertThat(stored).exists();
        assertThat(stored.toString()).endsWith(".webp");
        assertThat(stored.toString()).contains("profiles" + java.io.File.separator + id.substring(0, 2));
    }

    @Test
    void should_throw_when_emptyFile() {
        MultipartFile file = new MockMultipartFile("file", "empty.webp", "image/webp", new byte[0]);

        assertThatThrownBy(() -> underTest.storeProfileImage(file))
                .isInstanceOf(ImageStorageException.class)
                .hasMessageContaining("Empty file");
    }

    @Test
    void should_throw_when_exceedsMaxSize() {
        byte[] large = new byte[11_000_000]; // > 10MB
        MultipartFile file = new MockMultipartFile("file", "large.webp", "image/webp", large);

        assertThatThrownBy(() -> underTest.storeProfileImage(file))
                .isInstanceOf(ImageStorageException.class)
                .hasMessageContaining("Max 10MB");
    }

    @Test
    void should_throw_when_notWebP() {
        MultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", "PNG...".getBytes());

        assertThatThrownBy(() -> underTest.storeProfileImage(file))
                .isInstanceOf(ImageStorageException.class)
                .hasMessageContaining("Only WebP allowed");
    }

    @Test
    void should_throw_when_nullContentType() {
        MultipartFile file = new MockMultipartFile("file", "avatar", null, "data".getBytes());

        assertThatThrownBy(() -> underTest.storeProfileImage(file))
                .isInstanceOf(ImageStorageException.class)
                .hasMessageContaining("Only WebP allowed");
    }

    @Test
    void should_deleteExistingFile() {
        // Given: stored file
        byte[] webpBytes = "RIFF....WEBP".getBytes();
        MultipartFile file = new MockMultipartFile("file", "avatar.webp", "image/webp", webpBytes);
        String id = underTest.storeProfileImage(file);
        Path stored = underTest.resolvePath(id);
        assertThat(stored).exists();

        // When
        underTest.delete(id);

        // Then
        assertThat(stored).doesNotExist();
    }

    @Test
    void should_noop_when_deletingNullOrBlank() {
        // Should not throw
        underTest.delete(null);
        underTest.delete("");
        underTest.delete("   ");
    }

    @Test
    void should_resolvePath_withCorrectStructure() {
        String id = "a1b2c3d4-e5f6-7890-abcd-ef1234567890";
        Path path = underTest.resolvePath(id);

        assertThat(path.toString()).endsWith("profiles" + java.io.File.separator + "a1" + java.io.File.separator + id + ".webp");
    }
}