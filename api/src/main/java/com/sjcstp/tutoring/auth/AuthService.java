package com.sjcstp.tutoring.auth;

import com.sjcstp.tutoring.auth.AuthDtos.LoginRequest;
import com.sjcstp.tutoring.auth.AuthDtos.PortalVerifyRequest;
import com.sjcstp.tutoring.auth.AuthDtos.PortalVerifyResponse;
import com.sjcstp.tutoring.auth.AuthDtos.RefreshResponse;
import com.sjcstp.tutoring.auth.AuthDtos.SignupRequest;
import com.sjcstp.tutoring.auth.AuthDtos.TokenResponse;
import com.sjcstp.tutoring.auth.portal.PortalClient;
import com.sjcstp.tutoring.auth.portal.PortalErrors;
import com.sjcstp.tutoring.common.ApiException;
import com.sjcstp.tutoring.common.RateLimiter;
import com.sjcstp.tutoring.common.Tokens;
import com.sjcstp.tutoring.config.AppProperties;
import com.sjcstp.tutoring.user.User;
import com.sjcstp.tutoring.user.UserRepository;
import com.sjcstp.tutoring.user.UserResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
class AuthService {
    /** bcrypt 는 72바이트 뒤를 쓰지 못한다 */
    private static final int MAX_PASSWORD_BYTES = 72;

    private final PortalClient portal;
    private final VerificationStore verifications;
    private final RefreshTokenService refreshTokens;
    private final AccessTokens accessTokens;
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final RateLimiter limiter;
    private final AppProperties.RateLimit limits;
    private final Clock clock;
    private final String dummyHash;

    AuthService(PortalClient portal, VerificationStore verifications, RefreshTokenService refreshTokens, AccessTokens accessTokens,
            UserRepository users, PasswordEncoder passwords, RateLimiter limiter, AppProperties properties, Clock clock) {
        this.portal = portal;
        this.verifications = verifications;
        this.refreshTokens = refreshTokens;
        this.accessTokens = accessTokens;
        this.users = users;
        this.passwords = passwords;
        this.limiter = limiter;
        this.limits = properties.rateLimit();
        this.clock = clock;
        this.dummyHash = passwords.encode(Tokens.random());
    }

    PortalVerifyResponse verifyPortal(PortalVerifyRequest request, String ip) {
        limit("portal", limits.portal(), request.portalId(), ip);
        if (!request.portalId().matches("\\d{8}")) throw PortalErrors.authFailed();
        var student = portal.verify(request.portalId(), request.portalPassword());
        if (users.existsByStudentId(student.studentId())) throw alreadyRegistered();
        return new PortalVerifyResponse(
                verifications.create(student), student.name(), student.studentId(), student.department(), student.grade());
    }

    TokenResponse signup(SignupRequest request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw ApiException.validation("비밀번호가 너무 깁니다.");
        }
        var token = request.verificationToken();
        var student = verifications.find(token).orElseThrow(AuthService::invalidVerification).student();
        // 아이디만 고쳐 다시 시도할 수 있게 확인이 끝난 뒤에 인증을 쓴다
        if (users.existsByStudentId(student.studentId())) throw alreadyRegistered();
        if (users.existsByLoginId(request.loginId())) throw duplicateLoginId();
        var user = new User(request.loginId(), passwords.encode(request.password()), student.name(), student.studentId(),
                student.department(), request.grade() != null ? request.grade() : student.grade(), clock.instant());
        var verification = verifications.consume(token).orElseThrow(AuthService::invalidVerification);
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // 확인과 저장 사이에 다른 가입이 먼저 끝난 경우
            if (users.existsByStudentId(student.studentId())) throw alreadyRegistered();
            verifications.put(token, verification);
            if (users.existsByLoginId(request.loginId())) throw duplicateLoginId();
            throw e;
        }
        return tokens(user);
    }

    TokenResponse login(LoginRequest request, String ip) {
        limit("login", limits.login(), request.loginId(), ip);
        var user = users.findByLoginId(request.loginId()).orElse(null);
        // 없는 아이디도 같은 시간이 걸리게 해서 가입 여부를 알 수 없게 한다
        var matches = passwords.matches(request.password(), user != null ? user.getPasswordHash() : dummyHash);
        if (user == null || !matches) {
            throw ApiException.unauthorized("INVALID_CREDENTIALS", "아이디 또는 비밀번호가 올바르지 않습니다.");
        }
        return tokens(user);
    }

    RefreshResponse refresh(String refreshToken) {
        var rotated = Optional.ofNullable(refreshToken).flatMap(refreshTokens::rotate)
                .orElseThrow(() -> ApiException.unauthorized("INVALID_REFRESH_TOKEN", "다시 로그인해 주세요."));
        return new RefreshResponse(accessTokens.issue(rotated.userId()), rotated.token());
    }

    private TokenResponse tokens(User user) {
        return new TokenResponse(accessTokens.issue(user.getId()), refreshTokens.issue(user.getId()), UserResponse.from(user));
    }

    private void limit(String name, AppProperties.Limit limit, String id, String ip) {
        limiter.check(name + ":ip", ip, limit.perIp(), limits.window());
        limiter.check(name + ":id", Tokens.hash(id), limit.perId(), limits.window());
    }

    private static ApiException invalidVerification() {
        return ApiException.badRequest("INVALID_VERIFICATION", "재학생 인증을 다시 진행해 주세요.");
    }

    private static ApiException alreadyRegistered() {
        return ApiException.conflict("ALREADY_REGISTERED", "이미 가입된 학번입니다.");
    }

    private static ApiException duplicateLoginId() {
        return ApiException.conflict("DUPLICATE_LOGIN_ID", "이미 사용 중인 아이디입니다.");
    }
}
