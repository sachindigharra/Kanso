package com.kanso.web;

import com.kanso.domain.User;
import com.kanso.dto.Requests.Login;
import com.kanso.dto.Views.LoginResponse;
import com.kanso.dto.Views.UserView;
import com.kanso.repository.UserRepository;
import com.kanso.security.CurrentUser;
import com.kanso.security.JwtService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final UserRepository users;
    private final JwtService jwtService;
    private final CurrentUser currentUser;

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody Login req) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(req.email().trim(), req.password()));
        User user = users.findByEmailIgnoreCase(req.email().trim()).orElseThrow();
        return new LoginResponse(jwtService.generate(user), UserView.of(user));
    }

    @GetMapping("/me")
    public UserView me() {
        return UserView.of(currentUser.get());
    }
}
