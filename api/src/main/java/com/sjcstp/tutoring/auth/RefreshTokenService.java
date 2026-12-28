package com.sjcstp.tutoring.auth;

import com.sjcstp.tutoring.common.Tokens;
import com.sjcstp.tutoring.config.AppProperties;
import com.sjcstp.tutoring.user.UserRepository;
import java.time.Clock;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
class RefreshTokenService {
    record Rotated(long userId, String token) {}

    private final RefreshTokenRepository tokens;
    private final UserRepository users;
    private final AppProperties properties;
    private final Clock clock;

    @Transactional
    public String issue(long userId) {
        // 재발급(rotate)과 잠그는 순서를 맞춰 교착을 막는다
        users.findByIdForUpdate(userId);
        var now = clock.instant();
        tokens.deleteExpired(userId, now);
        var token = Tokens.random();
        tokens.save(new RefreshToken(userId, Tokens.hash(token), now, now.plus(properties.refreshToken().ttl())));
        return token;
    }

    /**
     * 쓴 토큰을 새 토큰으로 바꾼다. 이미 바꾼 토큰이 유예 시간 뒤에 다시 오면 도난으로 보고
     * 그 사용자의 토큰을 모두 폐기한다. 폐기가 롤백되지 않도록 예외 대신 빈 값을 돌려준다.
     */
    @Transactional
    public Optional<Rotated> rotate(String token) {
        var hash = Tokens.hash(token);
        var userId = tokens.findUserId(hash).orElse(null);
        if (userId == null) return Optional.empty();
        // 폐기와 동시에 새 토큰이 생겨 살아남지 않게 사용자 단위로 줄을 세운다
        users.findByIdForUpdate(userId);
        var found = tokens.findForUpdate(hash).orElse(null);
        var now = clock.instant();
        if (found == null || found.getRevokedAt() != null || !found.getExpiresAt().isAfter(now)) return Optional.empty();
        if (found.getUsedAt() == null) {
            found.setUsedAt(now);
        } else if (now.isAfter(found.getUsedAt().plus(properties.refreshToken().reuseGrace()))) {
            log.warn("재발급 토큰 재사용 감지, 전부 폐기: userId={}", userId);
            tokens.revokeAll(userId, now);
            return Optional.empty();
        }
        return Optional.of(new Rotated(userId, issue(userId)));
    }
}
