package com.example.phantom.auth;

import com.example.phantom.jwt.JwtAuthFilter;
import com.example.phantom.jwt.JwtTokenResolveService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final long expirationMs;

    public AuthController(AuthService authService, @Value("${jwt.expiration-ms}") long expirationMs) {
        this.authService = authService;
        this.expirationMs = expirationMs;
    }

    @PostMapping("/register")
    public ResponseEntity<RegisterResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse response) {
        RegisterResponse result = authService.register(request);
        setTokenCookie(result.getToken(), httpRequest, response);
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse response) {
        LoginResponse result = authService.login(request);
        setTokenCookie(result.getToken(), httpRequest, response);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/recover")
    public ResponseEntity<Map<String, String>> recover(@Valid @RequestBody RecoverRequest request) {
        return ResponseEntity.ok(authService.recover(request));
    }

    private void setTokenCookie(String token, HttpServletRequest request, HttpServletResponse response) {
        if (token == null) {
            return;
        }
        ResponseCookie cookie = ResponseCookie.from(JwtTokenResolveService.TOKEN_COOKIE, token)
                .httpOnly(true)
                .secure(request.isSecure())
                .sameSite("Lax")
                .path("/api")
                .maxAge(Duration.ofMillis(expirationMs))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
