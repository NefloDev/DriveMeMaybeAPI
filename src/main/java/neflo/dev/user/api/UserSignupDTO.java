package neflo.dev.user.api;

import org.springframework.web.multipart.MultipartFile;

public record UserSignupDTO(
        String email,
        String password,
        String name,
        String nickname,
        UserPreferences preferences,
        MultipartFile profileImage
) {

}
