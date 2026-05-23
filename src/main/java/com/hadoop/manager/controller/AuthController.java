package com.hadoop.manager.controller;

import com.hadoop.manager.entity.SysUser;
import com.hadoop.manager.entity.SysRole;
import com.hadoop.manager.mapper.SysUserMapper;
import com.hadoop.manager.security.CustomUserDetails;
import com.hadoop.manager.security.JwtTokenProvider;
import com.hadoop.manager.service.UserService;
import com.hadoop.manager.util.ApiResponse;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider tokenProvider;
    private final UserService userService;
    private final com.hadoop.manager.redis.TokenManager tokenManager;

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@RequestBody LoginRequest request) {
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.getUsername(), request.getPassword()));
        } catch (BadCredentialsException e) {
            return ApiResponse.error(401, "用户名或密码错误");
        }

        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
        SysUser user = userService.getById(userDetails.getUserId());
        if (user == null) {
            return ApiResponse.error(404, "用户不存在");
        }
        String token = tokenProvider.generateToken(user);
        // 保存到 Redis
        tokenManager.saveToken(token, user.getId(), tokenProvider.getExpirationMs());

        LoginResponse resp = new LoginResponse();
        resp.setToken(token);
        resp.setTokenType("Bearer");
        resp.setExpiresIn(tokenProvider.getExpirationMs());

        UserInfo ui = new UserInfo();
        ui.setId(user.getId());
        ui.setUsername(user.getUsername());
        ui.setRealName(user.getRealName());
        ui.setEmail(user.getEmail());
        ui.setRoles(user.getRoles().stream()
                .map(r -> new RoleInfo(r.getRoleCode(), r.getRoleName()))
                .collect(Collectors.toList()));
        resp.setUser(ui);

        log.info("User login: username={}", request.getUsername());
        return ApiResponse.success(resp);
    }

    @GetMapping("/me")
    public ApiResponse<UserInfo> getCurrentUser(HttpServletRequest request) {
        Long userId = CustomUserDetails.getCurrentUserId();
        if (userId == null) return ApiResponse.unauthorized("未登录");
        SysUser user = userService.getById(userId);
        if (user == null) return ApiResponse.error(404, "用户不存在");

        UserInfo ui = new UserInfo();
        ui.setId(user.getId());
        ui.setUsername(user.getUsername());
        ui.setRealName(user.getRealName());
        ui.setEmail(user.getEmail());
        ui.setRoles(user.getRoles().stream()
                .map(r -> new RoleInfo(r.getRoleCode(), r.getRoleName()))
                .collect(Collectors.toList()));
        return ApiResponse.success(ui);
    }

    /**
     * 登出（将 Token 加入 Redis 黑名单）
     */
    @PostMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest request) {
        String token = resolveToken(request);
        if (token != null) {
            Long userId = tokenProvider.getUserIdFromToken(token);
            tokenManager.logout(token, userId);
        }
        return ApiResponse.success(null, "已登出");
    }

    @PostMapping("/refresh")
    public ApiResponse<RefreshResponse> refreshToken(HttpServletRequest request) {
        String token = resolveToken(request);
        if (token == null || !tokenProvider.validateToken(token))
            return ApiResponse.unauthorized("Token无效");
        Long userId = tokenProvider.getUserIdFromToken(token);
        SysUser user = userService.getById(userId);
        if (user == null || user.getStatus() == 0)
            return ApiResponse.error(401, "用户已被禁用");
        String newToken = tokenProvider.generateToken(user);
        RefreshResponse resp = new RefreshResponse();
        resp.setToken(newToken);
        resp.setExpiresIn(tokenProvider.getExpirationMs());
        return ApiResponse.success(resp);
    }

    private String resolveToken(HttpServletRequest request) {
        String bearer = request.getHeader("Authorization");
        if (bearer != null && bearer.startsWith("Bearer "))
            return bearer.substring(7);
        return null;
    }

    @Data public static class LoginRequest { private String username; private String password; }
    @Data public static class LoginResponse { private String token; private String tokenType; private long expiresIn; private UserInfo user; }
    @Data public static class RefreshResponse { private String token; private long expiresIn; }
    @Data public static class UserInfo { private Long id; private String username; private String realName; private String email; private List<RoleInfo> roles; }
    @Data @AllArgsConstructor public static class RoleInfo { private String roleCode; private String roleName; }
}
