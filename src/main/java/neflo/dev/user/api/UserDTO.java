package neflo.dev.user.api;

import java.util.Optional;

public record UserDTO(
        String email,
        Optional<String> password,
        String name,
        String nickname,
        Optional<String> pfp,  // base64 legacy (opcional), mejor usar /api/v1/profile-images/user
        UserPreferences preferences
) {
}
