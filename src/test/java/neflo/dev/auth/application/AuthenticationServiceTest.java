package neflo.dev.auth.application;

import neflo.dev.auth.api.LoginResponse;
import neflo.dev.auth.api.RefreshTokenRequest;
import neflo.dev.shared.application.ImageStorageService;
import neflo.dev.shared.dto.TokenInformation;
import neflo.dev.shared.exception.AuthenticationException;
import neflo.dev.shared.exception.ValidationException;
import neflo.dev.shared.security.JwtService;
import neflo.dev.user.api.UserLoginDTO;
import neflo.dev.user.api.UserPreferences;
import neflo.dev.user.api.UserSignupDTO;
import neflo.dev.user.domain.RefreshTokenModel;
import neflo.dev.user.domain.UserModel;
import neflo.dev.user.infrastructure.persistence.RefreshTokenRepository;
import neflo.dev.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashSet;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

// Note: 5 collaborators exceed max-3-mocks; AuthenticationService couples registration,
// authentication and token issuance and is a refactor candidate.
@ExtendWith(MockitoExtension.class)
class AuthenticationServiceTest {

    @Mock
    UserRepository userRepository;

    @Mock
    RefreshTokenRepository refreshTokenRepository;

    @Mock
    PasswordEncoder passwordEncoder;

    @Mock
    AuthenticationManager authenticationManager;

    @Mock
    JwtService jwtService;

    @Mock
    ImageStorageService imageStorageService;

    @InjectMocks
    AuthenticationService underTest;

    private static UserSignupDTO signupDto(Optional<String> password, MultipartFile profileImage) {
        return new UserSignupDTO("ana@example.com", password.orElse("secret"), "Ana", "ana",
                new UserPreferences(false, "EN"), profileImage);
    }

    private static UserSignupDTO signupDto(Optional<String> password) {
        return signupDto(password, (MultipartFile) null);
    }

    private static UserSignupDTO signupDto() {
        return new UserSignupDTO("test@example.com", "secret", "Test", "test",
                new UserPreferences(false, "EN"), null);
    }

    private static UserModel persistedUser() {
        UserModel user = UserModel.builder().id(UUID.randomUUID())
                .email("ana@example.com").name("Ana").nickname("ana").password("encoded").build();
        user.setGroups(new HashSet<>());
        user.setTrips(new HashSet<>());
        return user;
    }

    private static RefreshTokenModel refreshTokenModel(UUID id, String tokenHash, UserModel user) {
        return RefreshTokenModel.builder()
                .id(id)
                .tokenHash(tokenHash)
                .user(user)
                .build();
    }

    @Test
    void should_signup_when_newUserWithoutPfp() {
        MultipartFile noImage = null;
        UserSignupDTO dto = signupDto(Optional.of("secret"), noImage);
        UserModel saved = persistedUser();
        UUID userId = saved.getId();

        given(userRepository.existsByEmail("ana@example.com")).willReturn(false);
        given(passwordEncoder.encode("secret")).willReturn("encoded");
        given(userRepository.save(any(UserModel.class))).willReturn(saved);
        given(jwtService.generateToken(saved)).willReturn(new TokenInformation("jwt", "refresh-token"));
        given(jwtService.hashToken("refresh-token")).willReturn("stored-hash");
        given(jwtService.getExpirationTime()).willReturn(3600000L);

        LoginResponse result = underTest.signup(dto);

        assertThat(result.token()).isEqualTo("jwt");
        assertThat(result.refreshToken()).isEqualTo("refresh-token");
        assertThat(result.expiresOn()).isEqualTo(3600000L);
        assertThat(result.userId()).isEqualTo(userId.toString());
        // Verify refresh token was added to user
        assertThat(saved.getRefreshTokens()).hasSize(1);
        assertThat(saved.getRefreshTokens().iterator().next().getTokenHash()).isEqualTo("stored-hash");
    }

    @Test
    void should_signup_withProfileImage_when_provided() {
        MultipartFile image = new MockMultipartFile("file", "avatar.webp", "image/webp", "RIFF....WEBP".getBytes());
        UserSignupDTO dto = signupDto(Optional.of("secret"), image);
        UserModel saved = persistedUser();
        UUID userId = saved.getId();
        String storedId = "stored-uuid-1234";

        given(userRepository.existsByEmail("ana@example.com")).willReturn(false);
        given(passwordEncoder.encode("secret")).willReturn("encoded");
        given(imageStorageService.storeProfileImage(any(MultipartFile.class))).willReturn(storedId);
        given(userRepository.save(any(UserModel.class))).willReturn(saved);
        given(jwtService.generateToken(saved)).willReturn(new TokenInformation("jwt", "refresh-token"));
        given(jwtService.hashToken("refresh-token")).willReturn("stored-hash");
        given(jwtService.getExpirationTime()).willReturn(1L);

        LoginResponse result = underTest.signup(dto);

        assertThat(result.token()).isEqualTo("jwt");
        assertThat(result.refreshToken()).isEqualTo("refresh-token");
        assertThat(result.userId()).isEqualTo(userId.toString());
    }

    @Test
    void should_throwAuthentication_when_emailTaken() {
        given(userRepository.existsByEmail("ana@example.com")).willReturn(true);

        assertThatThrownBy(() -> underTest.signup(signupDto(Optional.of("secret"))))
                .isInstanceOf(AuthenticationException.class)
                .hasMessageContaining("already in use");

        then(userRepository).should(never()).save(any());
    }

    @Test
    void should_throwValidation_when_passwordEmpty() {
        given(userRepository.existsByEmail("ana@example.com")).willReturn(false);

        assertThatThrownBy(() -> underTest.signup(signupDto(Optional.of(""))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Password field is empty");
    }

    @Test
    void should_authenticate_when_credentialsValid() {
        UserLoginDTO login = new UserLoginDTO("ana@example.com", "secret");
        UserModel user = persistedUser();
        UUID userId = user.getId();

        given(userRepository.findByEmail("ana@example.com")).willReturn(Optional.of(user));
        given(jwtService.generateToken(user)).willReturn(new TokenInformation("jwt", "refresh-token"));
        given(jwtService.hashToken("refresh-token")).willReturn("stored-hash");
        given(jwtService.getExpirationTime()).willReturn(5L);

        LoginResponse result = underTest.authenticate(login);

        assertThat(result.token()).isEqualTo("jwt");
        assertThat(result.refreshToken()).isEqualTo("refresh-token");
        assertThat(result.expiresOn()).isEqualTo(5L);
        assertThat(result.userId()).isEqualTo(userId.toString());
        then(authenticationManager).should().authenticate(any(UsernamePasswordAuthenticationToken.class));
    }

    @Test
    void should_throwAuthentication_when_managerRejects() {
        UserLoginDTO login = new UserLoginDTO("ana@example.com", "wrong");

        given(authenticationManager.authenticate(any())).willThrow(new RuntimeException("bad credentials"));

        assertThatThrownBy(() -> underTest.authenticate(login))
                .isInstanceOf(AuthenticationException.class)
                .hasMessageContaining("authenticating");
    }

    @Test
    void should_throwNoSuchElement_when_userVanishedAfterAuth() {
        UserLoginDTO login = new UserLoginDTO("ghost@example.com", "secret");

        given(userRepository.findByEmail("ghost@example.com")).willReturn(Optional.empty());

        assertThatThrownBy(() -> underTest.authenticate(login))
                .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void should_refresh_when_refreshTokenMatchesStoredHash() {
        UserModel user = persistedUser();
        UUID userId = user.getId();
        UUID refreshTokenId = UUID.randomUUID();
        RefreshTokenModel storedToken = refreshTokenModel(refreshTokenId, "stored-hash", user);

        given(refreshTokenRepository.findById(userId)).willReturn(Optional.of(storedToken));
        given(jwtService.hashToken("raw-refresh")).willReturn("stored-hash");
        given(jwtService.generateToken(user)).willReturn(new TokenInformation("refreshed", "new-refresh"));
        given(jwtService.hashToken("new-refresh")).willReturn("rotated-hash");
        given(jwtService.getExpirationTime()).willReturn(9L);

        LoginResponse result = underTest.refreshToken(new RefreshTokenRequest(userId.toString(), "raw-refresh"));

        assertThat(result.token()).isEqualTo("refreshed");
        assertThat(result.refreshToken()).isEqualTo("new-refresh");
        assertThat(result.expiresOn()).isEqualTo(9L);
        assertThat(result.userId()).isEqualTo(userId.toString());
        // Verify old token was removed and new one added
        assertThat(user.getRefreshTokens()).hasSize(1);
        assertThat(user.getRefreshTokens().iterator().next().getTokenHash()).isEqualTo("rotated-hash");
    }

    @Test
    void should_throwAuthentication_when_refreshTokenHashDoesNotMatch() {
        UserModel user = persistedUser();
        UUID userId = user.getId();
        UUID refreshTokenId = UUID.randomUUID();
        RefreshTokenModel storedToken = refreshTokenModel(refreshTokenId, "stored-hash", user);

        given(refreshTokenRepository.findById(userId)).willReturn(Optional.of(storedToken));
        given(jwtService.hashToken("forged-refresh")).willReturn("forged-hash");

        assertThatThrownBy(() -> underTest.refreshToken(new RefreshTokenRequest(userId.toString(), "forged-refresh")))
                .isInstanceOf(AuthenticationException.class)
                .hasMessageContaining("checking the user's session");

        then(jwtService).should(never()).generateToken(any(UserModel.class));
    }

    @Test
    void should_throwAuthentication_when_userNotFoundOnRefresh() {
        UUID unknownUser = UUID.randomUUID();

        given(refreshTokenRepository.findById(unknownUser)).willReturn(Optional.empty());

        assertThatThrownBy(() -> underTest.refreshToken(new RefreshTokenRequest(unknownUser.toString(), "raw-refresh")))
                .isInstanceOf(AuthenticationException.class)
                .hasMessageContaining("checking the user's session");
    }

    @Test
    void should_returnTrue_when_emailExists() {
        given(userRepository.existsByEmail("ana@example.com")).willReturn(true);

        assertThat(underTest.isUserRegistered(signupDto(Optional.of("x")))).isTrue();
    }

    @Test
    void should_returnFalse_when_emailUnknown() {
        given(userRepository.existsByEmail("ana@example.com")).willReturn(false);

        assertThat(underTest.isUserRegistered(signupDto(Optional.of("x")))).isFalse();
    }
}
