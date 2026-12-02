package neflo.dev.auth.api;

import neflo.dev.auth.application.AuthenticationService;
import neflo.dev.auth.application.GoogleAuthenticationService;
import neflo.dev.user.api.UserLoginDTO;
import neflo.dev.user.api.UserPreferences;
import neflo.dev.user.api.UserSignupDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class AuthenticationControllerTest {

    @Mock
    AuthenticationService authenticationService;

    @Mock
    GoogleAuthenticationService googleAuthenticationService;

    @InjectMocks
    AuthenticationController underTest;

    @Test
    void should_signup_when_dtoGiven() {
        UserSignupDTO dto = new UserSignupDTO("ana@example.com", "secret", "Ana", "ana",
                new UserPreferences(false, "EN"), (MultipartFile) null);
        LoginResponse expected = new LoginResponse("jwt", "refresh-token", 1L, "123");

        given(authenticationService.signup(dto)).willReturn(expected);

        // Controller expects individual @RequestPart parameters, not a DTO
        MockMultipartFile emptyFile = new MockMultipartFile("profileImage", "", "image/webp", new byte[0]);
        assertThat(underTest.registerUser("ana@example.com", "secret", "Ana", "ana",
                new UserPreferences(false, "EN"), emptyFile).getBody()).isEqualTo(expected);
    }

    @Test
    void should_login_when_credentialsGiven() {
        UserLoginDTO dto = new UserLoginDTO("ana@example.com", "secret");
        LoginResponse expected = new LoginResponse("jwt", "refresh-token", 1L, "123");

        given(authenticationService.authenticate(dto)).willReturn(expected);

        assertThat(underTest.login(dto).getBody()).isEqualTo(expected);
    }

    @Test
    void should_refresh_when_requestGiven() {
        RefreshTokenRequest request = new RefreshTokenRequest(UUID.randomUUID().toString(), "raw-refresh");
        LoginResponse expected = new LoginResponse("refreshed", "new-refresh", 2L, "123");

        given(authenticationService.refreshToken(request)).willReturn(expected);

        assertThat(underTest.authenticateUser(request).getBody()).isEqualTo(expected);
    }

    @Test
    void should_loginWithGoogle_when_tokenGiven() {
        LoginResponse expected = new LoginResponse("google-jwt", "refresh-token", 3L, "123");

        given(googleAuthenticationService.authenticate("google-id-token")).willReturn(expected);

        assertThat(underTest.authenticateGoogleUser(new GoogleLoginDTO("google-id-token")).getBody())
                .isEqualTo(expected);
    }
}
