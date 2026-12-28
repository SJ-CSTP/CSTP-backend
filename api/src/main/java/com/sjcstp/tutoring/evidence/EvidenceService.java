package com.sjcstp.tutoring.evidence;

import com.sjcstp.tutoring.common.ApiException;
import com.sjcstp.tutoring.config.TimeConfig;
import com.sjcstp.tutoring.session.Session;
import com.sjcstp.tutoring.session.SessionAccess;
import com.sjcstp.tutoring.storage.StorageService;
import com.sjcstp.tutoring.team.TeamRepository;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/** 사진 처리와 업로드는 오래 걸리므로 트랜잭션 밖에서 하고, DB 를 바꿀 때 한 번 더 확인한다. */
@Service
@RequiredArgsConstructor
class EvidenceService {
    private static final String CONTENT_TYPE = "image/jpeg";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy.MM.dd(E) HH:mm", Locale.KOREAN).withZone(TimeConfig.SEOUL);

    private final SessionAccess access;
    private final EvidenceRepository evidences;
    private final EvidenceViews views;
    private final EvidenceImage image;
    private final TeamRepository teams;
    private final StorageService storage;
    private final TransactionTemplate tx;
    private final Clock clock;

    private record Saved(EvidenceResponse response, String replacedKey) {}

    EvidenceResponse add(long sessionId, EvidenceKind kind, EvidenceSource source, MultipartFile file, long userId) {
        var capturedAt = clock.instant();
        var session = access.asTutor(sessionId, userId);
        access.requireNotSubmitted(sessionId);
        if (file == null || file.isEmpty()) throw ApiException.badRequest("NO_IMAGE", "사진이 없습니다.");
        requireSourceAllowed(session, source);

        var teamName = teams.findById(session.getTeamId()).orElseThrow().getName();
        // 회차 번호는 앞 회차를 지우면 바뀌므로 새기지 않는다
        var body = image.process(bytes(file), List.of(STAMP.format(capturedAt), teamName));
        // evidence/ 아래는 저장소 수명주기 정책으로 지워진다
        var key = "evidence/%d/%d/%s.jpg".formatted(session.getTeamId(), sessionId, UUID.randomUUID());
        storage.put(key, body, CONTENT_TYPE);
        try {
            var saved = tx.execute(status -> replace(sessionId, kind, source, key, capturedAt, userId));
            if (saved.replacedKey() != null) storage.deleteQuietly(List.of(saved.replacedKey()));
            return saved.response();
        } catch (RuntimeException e) {
            storage.deleteQuietly(List.of(key));
            throw e;
        }
    }

    private Saved replace(long sessionId, EvidenceKind kind, EvidenceSource source, String key, Instant capturedAt, long userId) {
        var session = access.lockEditable(sessionId, userId);
        requireSourceAllowed(session, source);
        var old = evidences.findBySessionIdAndKind(session.getId(), kind).orElse(null);
        if (old != null) {
            evidences.delete(old);
            evidences.flush();
        }
        var saved = evidences.save(new Evidence(session.getId(), kind, source, key, CONTENT_TYPE, capturedAt));
        return new Saved(views.view(saved), old == null ? null : old.getObjectKey());
    }

    void remove(long sessionId, long evidenceId, long userId) {
        List<String> keys = tx.execute(status -> {
            access.lockEditable(sessionId, userId);
            return evidences.findByIdAndSessionId(evidenceId, sessionId).map(e -> {
                evidences.delete(e);
                return List.of(e.getObjectKey());
            }).orElse(List.of());
        });
        storage.deleteQuietly(keys);
    }

    private static void requireSourceAllowed(Session session, EvidenceSource source) {
        if (source == EvidenceSource.SCREEN && !session.isOnline()) {
            throw ApiException.badRequest("SCREEN_ONLY_ONLINE", "화면 캡처는 온라인 회차에서만 쓸 수 있습니다.");
        }
    }

    private static byte[] bytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
