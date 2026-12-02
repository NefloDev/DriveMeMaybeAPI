package neflo.dev.shared.application;

import lombok.RequiredArgsConstructor;
import neflo.dev.group.infrastructure.persistence.GroupRepository;
import neflo.dev.shared.exception.ImageStorageException;
import neflo.dev.user.domain.UserModel;
import neflo.dev.user.infrastructure.persistence.UserRepository;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Files;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/profile-images")
@RequiredArgsConstructor
public class ProfileImageController {

    private final ImageStorageService storage;
    private final UserRepository userRepo;
    private final GroupRepository groupRepo;

    @GetMapping("/{id}")
    public ResponseEntity<FileSystemResource> serve(@PathVariable String id) {
        var path = storage.resolvePath(id);
        if (!Files.exists(path)) return ResponseEntity.notFound().build();

        var resource = new FileSystemResource(path.toFile());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("image/webp"))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic())
                .eTag(id)
                .body(resource);
    }

    @PostMapping(value = "/user", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> updateUserAvatar(@RequestParam MultipartFile file) {
        UUID userId = getCurrentUserId();
        return userRepo.findById(userId).map(user -> {
            storage.delete(user.getPfp());
            String id = storage.storeProfileImage(file);
            user.setPfp(id);
            userRepo.save(user);
            return ResponseEntity.ok(Map.of("avatarUrl", "/profile-images/" + id));
        }).orElseThrow(() -> new ImageStorageException("user-not-found", "User not found"));
    }

    @DeleteMapping("/user")
    public ResponseEntity<?> deleteUserAvatar() {
        UUID userId = getCurrentUserId();
        return userRepo.findById(userId).map(user -> {
            storage.delete(user.getPfp());
            user.setPfp(null);
            userRepo.save(user);
            return ResponseEntity.ok().build();
        }).orElseThrow(() -> new ImageStorageException("user-not-found", "User not found"));
    }

    @PostMapping(value = "/group/{groupId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> updateGroupAvatar(@PathVariable UUID groupId,
                                                @RequestParam MultipartFile file) {
        UUID userId = getCurrentUserId();
        return groupRepo.findById(groupId)
                .filter(g -> g.getMembers().stream().anyMatch(m -> m.getId().equals(userId)))
                .map(group -> {
                    storage.delete(group.getPfp());
                    String id = storage.storeProfileImage(file);
                    group.setPfp(id);
                    groupRepo.save(group);
                    return ResponseEntity.ok(Map.of("avatarUrl", "/profile-images/" + id));
                })
                .orElseThrow(() -> new ImageStorageException("group-not-found", "Group not found or access denied"));
    }

    @DeleteMapping("/group/{groupId}")
    public ResponseEntity<?> deleteGroupAvatar(@PathVariable UUID groupId) {
        UUID userId = getCurrentUserId();
        return groupRepo.findById(groupId)
                .filter(g -> g.getMembers().stream().anyMatch(m -> m.getId().equals(userId)))
                .map(group -> {
                    storage.delete(group.getPfp());
                    group.setPfp(null);
                    groupRepo.save(group);
                    return ResponseEntity.ok().build();
                })
                .orElseThrow(() -> new ImageStorageException("group-not-found", "Group not found or access denied"));
    }

    private UUID getCurrentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new ImageStorageException("unauthenticated", "User not authenticated");
        }
        String email = auth.getName();
        return userRepo.findByEmail(email)
                .map(UserModel::getId)
                .orElseThrow(() -> new ImageStorageException("user-not-found", "Authenticated user not found"));
    }
}