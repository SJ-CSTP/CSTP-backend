package com.sjcstp.tutoring.auth;

import com.sjcstp.tutoring.auth.AuthDtos.LoginRequest;
import com.sjcstp.tutoring.auth.AuthDtos.PortalVerifyRequest;
import com.sjcstp.tutoring.auth.AuthDtos.PortalVerifyResponse;
import com.sjcstp.tutoring.auth.AuthDtos.RefreshRequest;
import com.sjcstp.tutoring.auth.AuthDtos.RefreshResponse;
import com.sjcstp.tutoring.auth.AuthDtos.SignupRequest;
import com.sjcstp.tutoring.auth.AuthDtos.TokenResponse;
import com.sjcstp.tutoring.common.ClientIp;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@SecurityRequirements
@RequiredArgsConstructor
class AuthController {
    private final AuthService auth;
    private final ClientIp clientIp;

    @PostMapping("/portal-verify")
    PortalVerifyResponse verifyPortal(@Valid @RequestBody PortalVerifyRequest request, HttpServletRequest http) {
        return auth.verifyPortal(request, clientIp.of(http));
    }

    @PostMapping("/signup")
    TokenResponse signup(@Valid @RequestBody SignupRequest request) {
        return auth.signup(request);
    }

    @PostMapping("/login")
    TokenResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return auth.login(request, clientIp.of(http));
    }

    @PostMapping("/refresh")
    RefreshResponse refresh(@RequestBody RefreshRequest request) {
        return auth.refresh(request.refreshToken());
    }
}
