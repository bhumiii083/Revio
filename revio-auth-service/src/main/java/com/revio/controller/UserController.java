package com.revio.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.revio.common.security.CurrentUser;
import com.revio.dto.UserDtos.AdminCreateUserRequest;
import com.revio.dto.UserDtos.EnabledRequest;
import com.revio.dto.UserDtos.RoleRequest;
import com.revio.dto.UserDtos.UpdateUserRequest;
import com.revio.dto.UserDtos.UserResponse;
import com.revio.service.UserService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    /** Any signed-in user can update their own profile. Declared before /{id} so "me" is not an id. */
    @PutMapping("/me")
    public ResponseEntity<UserResponse> updateMe(@Valid @RequestBody UpdateUserRequest request) {
        return ResponseEntity.ok(userService.updateSelf(CurrentUser.require().userId(), request));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<UserResponse>> all() {
        return ResponseEntity.ok(userService.list());
    }

    /** Admins can read anyone; everyone else only themselves. */
    @GetMapping("/{id}")
    public ResponseEntity<UserResponse> byId(@PathVariable Long id) {
        return ResponseEntity.ok(userService.get(id, CurrentUser.require()));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> create(@Valid @RequestBody AdminCreateUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.adminCreate(request));
    }

    @PutMapping("/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> role(@PathVariable Long id, @Valid @RequestBody RoleRequest request) {
        return ResponseEntity.ok(userService.changeRole(id, request.role(), CurrentUser.require()));
    }

    @PutMapping("/{id}/enabled")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> enabled(@PathVariable Long id, @Valid @RequestBody EnabledRequest request) {
        return ResponseEntity.ok(userService.setEnabled(id, request.enabled(), CurrentUser.require()));
    }
}
