package com.cirotafuri.booking.web;

import com.cirotafuri.booking.repo.UserRepository;
import com.cirotafuri.booking.service.AuthService;
import com.cirotafuri.booking.service.CurrentUser;
import com.cirotafuri.booking.web.Dtos.*;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class AuthController {
    private final AuthService auth;
    private final UserRepository users;

    public AuthController(AuthService auth, UserRepository users) {
        this.auth = auth;
        this.users = users;
    }

    @PostMapping("/auth/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest req) {
        var r = auth.login(req.email(), req.password());
        return new LoginResponse(r.token(), r.expiresAt(), UserDto.of(r.user()));
    }

    @GetMapping("/me")
    public UserDto me(@AuthenticationPrincipal CurrentUser me) {
        return UserDto.of(users.findById(me.id()).orElseThrow());
    }
}
