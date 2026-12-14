package com.restaurant.backend.controller;

import com.restaurant.backend.dto.AuthDtos.CreateUserRequest;
import com.restaurant.backend.dto.AuthDtos.UpdateUserRequest;
import com.restaurant.backend.dto.AuthDtos.UserResponse;
import com.restaurant.backend.service.AuthTokenService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Staff account management. Access is restricted to ADMIN by SecurityConfig.
 */
@RestController
@RequestMapping("/api/admin/users")
@CrossOrigin(origins = "*")
public class AdminUserController {

    private final AuthTokenService authTokenService;

    public AdminUserController(AuthTokenService authTokenService) {
        this.authTokenService = authTokenService;
    }

    @GetMapping
    public List<UserResponse> getUsers() {
        return authTokenService.getUsers();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse createUser(@RequestBody CreateUserRequest request) {
        return authTokenService.createUser(request);
    }

    @PatchMapping("/{id}")
    public UserResponse updateUser(@PathVariable Long id,
                                   @RequestBody UpdateUserRequest request) {
        return authTokenService.updateUser(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteUser(@PathVariable Long id,
                           org.springframework.security.core.Authentication authentication) {
        authTokenService.deleteUser(id, authentication == null ? null : authentication.getName());
    }
}
