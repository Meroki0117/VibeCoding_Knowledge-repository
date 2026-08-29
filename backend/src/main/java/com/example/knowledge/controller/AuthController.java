package com.example.knowledge.controller;

import com.example.knowledge.dto.ApiResponse;
import com.example.knowledge.entity.User;
import com.example.knowledge.repository.UserRepository;
import com.example.knowledge.security.CurrentUser;
import com.example.knowledge.security.JwtService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class AuthController {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    AuthController(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @PostMapping("/auth/register")
    ApiResponse<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        if (users.existsByEmail(request.email())) throw new IllegalArgumentException("邮箱已注册");
        User user = new User();
        user.email = request.email();
        user.displayName = request.displayName();
        user.passwordHash = passwordEncoder.encode(request.password());
        users.save(user);
        return ApiResponse.ok(new AuthResponse(jwtService.issue(user), UserDto.from(user)));
    }

    @PostMapping("/auth/login")
    ApiResponse<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        User user = users.findByEmail(request.email()).orElseThrow(() -> new IllegalArgumentException("邮箱或密码错误"));
        if (!passwordEncoder.matches(request.password(), user.passwordHash)) {
            throw new IllegalArgumentException("邮箱或密码错误");
        }
        return ApiResponse.ok(new AuthResponse(jwtService.issue(user), UserDto.from(user)));
    }

    @PostMapping("/auth/logout")
    ApiResponse<Void> logout() {
        return ApiResponse.ok(null);
    }

    @GetMapping("/users/me")
    ApiResponse<CurrentUser> me(@AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(user);
    }
}

record RegisterRequest(@Email String email, @Size(min = 6, message = "密码至少 6 位") String password, @NotBlank String displayName) {}
record LoginRequest(@Email String email, @NotBlank String password) {}
record AuthResponse(String token, UserDto user) {}
record UserDto(Long id, String email, String displayName, String role, String avatarUrl) {
    static UserDto from(User user) {
        return new UserDto(user.id, user.email, user.displayName, user.role, user.avatarUrl);
    }
}
