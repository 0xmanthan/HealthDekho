package com.healthDekho.backend.controller;

import com.healthDekho.backend.dto.auth.CustomerProfileResponse;
import com.healthDekho.backend.dto.auth.LoginRequest;
import com.healthDekho.backend.dto.auth.LoginResponse;
import com.healthDekho.backend.security.CurrentCustomer;
import com.healthDekho.backend.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final CurrentCustomer currentCustomer;

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @GetMapping("/me")
    public CustomerProfileResponse me() {
        return authService.profile(currentCustomer);
    }
}
