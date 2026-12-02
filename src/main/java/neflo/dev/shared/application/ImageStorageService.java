package neflo.dev.shared.application;

import lombok.RequiredArgsConstructor;
import neflo.dev.shared.exception.ImageStorageException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ImageStorageService {

    @Value("${storage.path}")
    private String storageRoot;

    public String storeProfileImage(MultipartFile file) {
        validate(file);
        String id = UUID.randomUUID().toString();
        String filename = id + ".webp";

        Path dir = Path.of(storageRoot, "profiles", id.substring(0, 2));
        Path target = dir.resolve(filename);

        try {
            Files.createDirectories(dir);
            Path tmp = Files.createTempFile(dir, "up-", ".tmp");
            file.transferTo(tmp.toFile());
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE);
            return id;
        } catch (IOException e) {
            throw new ImageStorageException("save-image-error", "Failed to save image", e);
        }
    }

    public Path resolvePath(String id) {
        return Path.of(storageRoot, "profiles", id.substring(0, 2), id + ".webp");
    }

    public void delete(String id) {
        if (id == null || id.isBlank()) return;
        try { Files.deleteIfExists(resolvePath(id)); }
        catch (IOException ignored) {}
    }

    private void validate(MultipartFile f) {
        if (f.isEmpty()) throw new ImageStorageException("empty-file", "Empty file");
        if (f.getSize() > 10_485_760) throw new ImageStorageException("file-too-big", "Max 10MB");
        String ct = f.getContentType();
        if (ct == null || !ct.equals("image/webp")) throw new ImageStorageException("wrong-file-format", "Only WebP allowed");
    }
}
