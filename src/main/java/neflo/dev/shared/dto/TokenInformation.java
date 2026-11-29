package neflo.dev.shared.dto;

public record TokenInformation(
        String jwtToken,
        String refreshToken
) {
}
