package neflo.dev.auth.api;

public record LoginResponse(
        String token,
        String refreshToken,
        long expiresOn,
        String userId
) {
}
