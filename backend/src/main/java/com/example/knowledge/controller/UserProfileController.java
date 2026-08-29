package com.example.knowledge.controller;

import com.example.knowledge.dto.ApiResponse;
import com.example.knowledge.entity.User;
import com.example.knowledge.repository.UserRepository;
import com.example.knowledge.security.CurrentUser;
import com.example.knowledge.service.OssStorageService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/users/me")
class UserProfileController {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final OssStorageService ossStorage;

    UserProfileController(UserRepository users, PasswordEncoder passwordEncoder, OssStorageService ossStorage) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.ossStorage = ossStorage;
    }

    @PutMapping
    ApiResponse<UserDto> updateProfile(@AuthenticationPrincipal CurrentUser currentUser,
                                       @RequestBody UpdateProfileRequest request) {
        User user = getUser(currentUser);
        if (request.displayName() == null || request.displayName().isBlank()) {
            throw new IllegalArgumentException("用户名称不能为空");
        }
        user.displayName = request.displayName().trim();
        users.save(user);
        return ApiResponse.ok(UserDto.from(user));
    }

    @PutMapping("/password")
    ApiResponse<Void> updatePassword(@AuthenticationPrincipal CurrentUser currentUser,
                                     @RequestBody UpdatePasswordRequest request) {
        User user = getUser(currentUser);
        if (!passwordEncoder.matches(request.oldPassword(), user.passwordHash)) {
            throw new IllegalArgumentException("原密码错误");
        }
        if (request.newPassword() == null || request.newPassword().length() < 6) {
            throw new IllegalArgumentException("新密码至少 6 位");
        }
        user.passwordHash = passwordEncoder.encode(request.newPassword());
        users.save(user);
        return ApiResponse.ok(null);
    }

    @PostMapping("/avatar")
    ApiResponse<UserDto> uploadAvatar(@AuthenticationPrincipal CurrentUser currentUser,
                                      @RequestParam MultipartFile file) {
        User user = getUser(currentUser);
        user.avatarUrl = ossStorage.uploadAvatar(user.id, file);
        users.save(user);
        return ApiResponse.ok(UserDto.from(user));
    }

    private User getUser(CurrentUser currentUser) {
        return users.findById(currentUser.id()).orElseThrow(() -> new SecurityException("用户不存在"));
    }
}

record UpdateProfileRequest(@NotBlank String displayName) {}
record UpdatePasswordRequest(@NotBlank String oldPassword, @Size(min = 6) String newPassword) {}
