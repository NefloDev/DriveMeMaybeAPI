package neflo.dev.auth.api;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import neflo.dev.auth.application.AuthenticationService;
import neflo.dev.auth.application.GoogleAuthenticationService;
import neflo.dev.user.api.UserDTO;
import neflo.dev.user.api.UserLoginDTO;
import neflo.dev.user.api.UserPreferences;
import neflo.dev.user.api.UserSignupDTO;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RequiredArgsConstructor
@RestController
@Slf4j
@RequestMapping("/auth")
public class AuthenticationController {

    private final AuthenticationService authenticationService;
    private final GoogleAuthenticationService googleAuthenticationService;

    @PostMapping(path = "/signup", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<LoginResponse> registerUser(
            @RequestPart("email") String email,
            @RequestPart("password") String password,
            @RequestPart("name") String name,
            @RequestPart("nickname") String nickname,
            @RequestPart("preferences") UserPreferences preferences,
            @RequestPart(value = "profileImage", required = false) MultipartFile profileImage) {
        log.info("DriveMeMaybeAPIAPI.Authentication >> SignUp :: START");
        return ResponseEntity.ok(authenticationService.signup(new UserSignupDTO(email, password, name, nickname, preferences, profileImage)));
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@RequestBody UserLoginDTO loginDTO) {
        log.info("DriveMeMaybeAPIAPI.Authentication >> Login :: START");
        return ResponseEntity.ok(authenticationService.authenticate(loginDTO));
    }

    @PostMapping("/refresh")
    public ResponseEntity<LoginResponse> authenticateUser(@RequestBody RefreshTokenRequest request) {
        log.info("DriveMeMaybeAPIAPI.Authentication >> Refresh :: START");
        return ResponseEntity.ok(authenticationService.refreshToken(request));
    }

    @PostMapping("/google/login")
    public ResponseEntity<LoginResponse> authenticateGoogleUser(@RequestBody GoogleLoginDTO request) {
        log.info("DriveMeMaybeAPIAPI.Authentication >> Google Login :: START");
        return ResponseEntity.ok(googleAuthenticationService.authenticate(request.idToken()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody RefreshTokenRequest request) {
        log.info("DriveMeMaybeAPIAPI.Authentication >> Logout :: START");
        authenticationService.logout(request);
        return ResponseEntity.ok().build();
    }

}
