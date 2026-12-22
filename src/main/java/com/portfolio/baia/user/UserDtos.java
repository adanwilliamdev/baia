package com.portfolio.baia.user;

import com.portfolio.baia.common.MaxUtf8Bytes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class UserDtos {

    private UserDtos() {
    }

    public record CreateUserRequest(
            @NotBlank @Size(min = 3, max = 100) String username,
            // bcrypt considera no máximo 72 bytes
            @NotBlank @Size(min = 8, max = 72) @MaxUtf8Bytes(72) String password,
            /** MEMBER (padrão) ou TENANT_ADMIN. */
            Role role) {
    }

    /** PATCH parcial: campos nulos não mudam. */
    public record UpdateUserRequest(Role role, Boolean enabled) {
    }

    public record UserResponse(UUID id, String username, Role role, boolean enabled, Instant createdAt) {
        public static UserResponse from(User u) {
            return new UserResponse(u.getId(), u.getUsername(), u.getRole(), u.isEnabled(), u.getCreatedAt());
        }
    }
}
