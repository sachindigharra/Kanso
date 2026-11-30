package com.kanso.web;

import com.kanso.config.KansoProperties;
import com.kanso.domain.User;
import com.kanso.dto.Requests.Login;
import com.kanso.dto.Requests.Register;
import com.kanso.dto.Views.AuthOptions;
import com.kanso.dto.Views.LoginResponse;
import com.kanso.dto.Views.RegistrationResult;
import com.kanso.dto.Views.UserView;
import com.kanso.repository.UserRepository;
import com.kanso.security.CurrentUser;
import com.kanso.security.JwtService;
import com.kanso.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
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
    private final UserService userService;
    private final KansoProperties properties;

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody Login req) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(req.email().trim(), req.password()));
        User user = users.findByEmailIgnoreCase(req.email().trim()).orElseThrow();
        // Checked only after the password is verified so account state is not revealed to anyone guessing e-mails.
        if (!user.isApproved()) {
            throw ApiException.forbidden("Your account is awaiting administrator approval.");
        }
        if (!user.isActive()) {
            throw ApiException.forbidden("Your account has been deactivated. Contact an administrator.");
        }
        return new LoginResponse(jwtService.generate(user), UserView.of(user));
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public RegistrationResult register(@Valid @RequestBody Register req) {
        return userService.register(req);
    }

    /** Lets the sign-in page hide the registration link when sign-up is switched off. */
    @GetMapping("/options")
    public AuthOptions options() {
        return new AuthOptions(properties.registration().enabled());
    }

    @GetMapping("/me")
    public UserView me() {
        return UserView.of(currentUser.get());
    }
}
