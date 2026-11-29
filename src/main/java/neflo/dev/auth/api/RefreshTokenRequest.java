package neflo.dev.auth.api;

public record RefreshTokenRequest (
        String userId,
        String refreshToken
) {}
