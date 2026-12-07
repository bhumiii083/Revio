package com.revio.dto;

import com.revio.common.security.ActorType;
import com.revio.entity.Role;
import com.revio.entity.User;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class UserDtos {

    private UserDtos() {}

    public record UserResponse(Long id, String name, String email, Role role, ActorType actorType, boolean enabled) {
        public static UserResponse from(User u) {
            return new UserResponse(u.getId(), u.getName(), u.getEmail(), u.getRole(), u.getActorType(),
                    u.isEnabled());
        }
    }

    public record UpdateUserRequest(@Size(max = 100) String name, @Email @Size(max = 190) String email) {
    }

    /** Admin creates any account, including ADMIN and BOT (AI reviewer) accounts. */
    public record AdminCreateUserRequest(
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Email @Size(max = 190) String email,
            @NotBlank @Pattern(regexp = AuthDtos.PASSWORD_RULE, message = AuthDtos.PASSWORD_MSG) String password,
            @NotNull Role role,
            ActorType actorType) {
    }

    public record RoleRequest(@NotNull Role role) {
    }

    public record EnabledRequest(@NotNull Boolean enabled) {
    }
}
