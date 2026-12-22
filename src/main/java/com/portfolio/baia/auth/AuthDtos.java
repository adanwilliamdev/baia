package com.portfolio.baia.auth;

import com.portfolio.baia.common.MaxUtf8Bytes;
import com.portfolio.baia.user.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
    }

    public record ChangePasswordRequest(
            @NotBlank String currentPassword,
            // bcrypt considera no máximo 72 bytes
            @NotBlank @Size(min = 8, max = 72) @MaxUtf8Bytes(72) String newPassword) {
    }

    public record TokenResponse(String accessToken, String refreshToken, String tokenType, long expiresIn,
                                Role role, String tenant) {
    }

    public record CurrentUserResponse(UUID id, String username, Role role, String tenant) {
    }
}
