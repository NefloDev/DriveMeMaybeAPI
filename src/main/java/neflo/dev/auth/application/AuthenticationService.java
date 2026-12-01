package neflo.dev.auth.application;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import neflo.dev.auth.api.LoginResponse;
import neflo.dev.auth.api.RefreshTokenRequest;
import neflo.dev.shared.application.ImageStorageService;
import neflo.dev.shared.dto.TokenInformation;
import neflo.dev.shared.exception.AuthenticationException;
import neflo.dev.shared.exception.ValidationException;
import neflo.dev.shared.security.JwtService;
import neflo.dev.user.api.UserDTO;
import neflo.dev.user.api.UserLoginDTO;
import neflo.dev.user.api.UserSignupDTO;
import neflo.dev.user.domain.RefreshTokenModel;
import neflo.dev.user.domain.UserModel;
import neflo.dev.user.infrastructure.persistence.RefreshTokenRepository;
import neflo.dev.user.infrastructure.persistence.UserRepository;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthenticationService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final ImageStorageService imageStorageService;
    private final JwtService jwtService;

    public boolean isUserRegistered(UserSignupDTO userDTO) {
        return userRepository.existsByEmail(userDTO.email());
    }

    public boolean isUserRegistered(UserDTO userDTO) {
        return userRepository.existsByEmail(userDTO.email());
    }

    public LoginResponse signup(UserSignupDTO userDTO) {
        if (isUserRegistered(userDTO)) {
            throw new AuthenticationException("user-registered", "That email is already in use");
        }

        if (userDTO.password().isEmpty()) {
            throw new ValidationException("empty-password", "Password field is empty.");
        }

        UserModel user = UserModel.builder()
                .email(userDTO.email())
                .name(userDTO.name())
                .nickname(userDTO.nickname())
                .password(passwordEncoder.encode(userDTO.password()))
                .build();

        if (userDTO.profileImage() != null) {
            String imageUUID = imageStorageService.storeProfileImage(userDTO.profileImage());
            user.setPfp(imageUUID);
        }

        user = userRepository.save(user);
        log.info("DriveMeMaybeAPIAPI.Authentication >> SignUp :: Signup successful");

        TokenInformation token = jwtService.generateToken(user);

        LocalDateTime now = LocalDateTime.now();
        user.addRefreshToken(RefreshTokenModel.builder()
                .tokenHash(jwtService.hashToken(token.refreshToken()))
                .createdAt(now.toInstant(ZoneOffset.ofHours(1)))
                .build());
        userRepository.save(user);
        log.info("DriveMeMaybeAPIAPI.Authentication >> SignUp :: Token generated");

        return new LoginResponse(token.jwtToken(), token.refreshToken(), jwtService.getExpirationTime(), user.getId().toString());
    }

    public LoginResponse authenticate(UserLoginDTO userLoginDTO) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(userLoginDTO.email(), userLoginDTO.password())
            );
        } catch (Exception e) {
            throw new AuthenticationException("user-authentication-exception", "There was an issue authenticating the current user, try again later.");
        }
        log.info("DriveMeMaybeAPIAPI.Authentication >> Login :: Authentication successful");

        UserModel user = userRepository.findByEmail(userLoginDTO.email()).orElseThrow();

        TokenInformation token = jwtService.generateToken(user);

        LocalDateTime now = LocalDateTime.now();
        user.addRefreshToken(RefreshTokenModel.builder()
                .tokenHash(jwtService.hashToken(token.refreshToken()))
                .createdAt(now.toInstant(ZoneOffset.ofHours(1)))
                .build());
        userRepository.save(user);
        log.info("DriveMeMaybeAPIAPI.Authentication >> Login :: Token generated");

        return new LoginResponse(token.jwtToken(), token.refreshToken(), jwtService.getExpirationTime(), user.getId().toString());
    }

    public LoginResponse refreshToken(RefreshTokenRequest request) {
        RefreshTokenModel refreshTokenModel = refreshTokenRepository.findById(UUID.fromString(request.userId())).orElse(null);

        if (refreshTokenModel == null || refreshTokenModel.getUser() == null || !refreshTokenModel.getTokenHash().equals(jwtService.hashToken(request.refreshToken()))) {
            throw new AuthenticationException("refresh-token-exception", "There was an issue checking the user's session.");
        }
        UserModel user = refreshTokenModel.getUser();

        TokenInformation token = jwtService.generateToken(user);

        LocalDateTime now = LocalDateTime.now();
        user.addRefreshToken(RefreshTokenModel.builder()
                .tokenHash(jwtService.hashToken(token.refreshToken()))
                .createdAt(now.toInstant(ZoneOffset.ofHours(1)))
                .build());
        userRepository.save(user);
        log.info("DriveMeMaybeAPIAPI.Authentication >> Refresh :: Token generated");

        return new LoginResponse(token.jwtToken(), token.refreshToken(), jwtService.getExpirationTime(), user.getId().toString());
    }

    public void logout(RefreshTokenRequest request) {
        RefreshTokenModel refreshTokenModel = refreshTokenRepository.findById(UUID.fromString(request.userId())).orElse(null);

        if (refreshTokenModel == null || refreshTokenModel.getUser() == null || !refreshTokenModel.getTokenHash().equals(jwtService.hashToken(request.refreshToken()))) {
            throw new AuthenticationException("refresh-token-exception", "There was an issue checking the user's session.");
        }
        UserModel user = refreshTokenModel.getUser();

        user.removeRefreshToken(refreshTokenModel);
        userRepository.save(user);
        log.info("DriveMeMaybeAPIAPI.Authentication >> Logout :: Token cleared -- Device's session closed");
    }

}
