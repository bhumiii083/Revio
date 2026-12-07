package com.revio.service;

import java.util.List;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.revio.common.error.ApiException;
import com.revio.common.security.ActorType;
import com.revio.common.security.AuthenticatedUser;
import com.revio.dto.UserDtos.AdminCreateUserRequest;
import com.revio.dto.UserDtos.UpdateUserRequest;
import com.revio.dto.UserDtos.UserResponse;
import com.revio.entity.Role;
import com.revio.entity.User;
import com.revio.repo.UserRepository;

@Service
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AuthService authService;

    public UserService(UserRepository users, PasswordEncoder encoder, AuthService authService) {
        this.users = users;
        this.encoder = encoder;
        this.authService = authService;
    }

    @Transactional(readOnly = true)
    public UserResponse get(long id, AuthenticatedUser caller) {
        if (!caller.isAdmin() && caller.userId() != id) {
            throw ApiException.forbidden("You can only view your own profile");
        }
        return UserResponse.from(find(id));
    }

    @Transactional(readOnly = true)
    public List<UserResponse> list() {
        return users.findAll().stream().map(UserResponse::from).toList();
    }

    @Transactional
    public UserResponse updateSelf(long id, UpdateUserRequest req) {
        User u = find(id);
        if (req.name() != null && !req.name().isBlank()) {
            u.setName(req.name().trim());
        }
        if (req.email() != null && !req.email().isBlank()) {
            String email = AuthService.normalize(req.email());
            if (!email.equals(u.getEmail()) && users.existsByEmail(email)) {
                throw ApiException.conflict("Email already registered");
            }
            u.setEmail(email);
        }
        return UserResponse.from(users.save(u));
    }

    @Transactional
    public UserResponse adminCreate(AdminCreateUserRequest req) {
        String email = AuthService.normalize(req.email());
        if (users.existsByEmail(email)) {
            throw ApiException.conflict("Email already registered");
        }
        User u = new User();
        u.setName(req.name().trim());
        u.setEmail(email);
        u.setPassword(encoder.encode(req.password()));
        u.setRole(req.role());
        u.setActorType(req.actorType() == null ? ActorType.HUMAN : req.actorType());
        u.setEnabled(true);
        return UserResponse.from(users.save(u));
    }

    @Transactional
    public UserResponse changeRole(long id, Role role, AuthenticatedUser caller) {
        User u = find(id);
        if (caller.userId() == id) {
            throw ApiException.badRequest("You cannot change your own role");
        }
        if (u.getRole() == Role.ADMIN && role != Role.ADMIN && users.countByRole(Role.ADMIN) <= 1) {
            throw ApiException.conflict("Cannot remove the last administrator");
        }
        u.setRole(role);
        users.save(u);
        authService.revokeAll(id); // force a fresh login so the new role takes effect
        return UserResponse.from(u);
    }

    @Transactional
    public UserResponse setEnabled(long id, boolean enabled, AuthenticatedUser caller) {
        User u = find(id);
        if (caller.userId() == id && !enabled) {
            throw ApiException.badRequest("You cannot disable your own account");
        }
        u.setEnabled(enabled);
        users.save(u);
        if (!enabled) {
            authService.revokeAll(id);
        }
        return UserResponse.from(u);
    }

    private User find(long id) {
        return users.findById(id).orElseThrow(() -> ApiException.notFound("User not found"));
    }
}
