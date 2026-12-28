package com.sjcstp.tutoring.session;

import com.sjcstp.tutoring.common.ApiException;
import com.sjcstp.tutoring.session.SessionCorrection.Type;
import com.sjcstp.tutoring.storage.StorageService;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** 회차와 딸린 기록을 지우고 뒤 회차 번호를 당긴다. 사진 파일은 DB 를 지운 뒤에 치운다. */
@Component
@RequiredArgsConstructor
class SessionDeleter {
    private static final List<String> CHILD_TABLES = List.of("attendances", "evidences", "weekly_reports", "tutee_evaluations");

    private final SessionAccess access;
    private final SessionCorrectionRepository corrections;
    private final StorageService storage;
    private final TransactionTemplate tx;
    private final JdbcClient jdbc;
    private final Clock clock;

    void delete(long sessionId, long userId) {
        var keys = tx.execute(status -> deleteRows(sessionId, userId));
        storage.deleteQuietly(keys);
    }

    private List<String> deleteRows(long sessionId, long userId) {
        var session = access.lockEditable(sessionId, userId);
        var laterSubmitted = jdbc.sql("""
                select count(*) from sessions s join weekly_reports w on w.session_id = s.id
                where s.team_id = ? and s.number > ? and w.status = 'SUBMITTED'""")
                .params(session.getTeamId(), session.getNumber()).query(Integer.class).single();
        if (laterSubmitted > 0) {
            throw ApiException.conflict("LATER_REPORT_SUBMITTED",
                    "뒤 회차의 보고서를 이미 제출해 회차 번호를 당길 수 없습니다. 뒤 회차 보고서를 먼저 \"다시 수정\"으로 열어 주세요.");
        }
        corrections.saveAndFlush(new SessionCorrection(session, userId, Type.DELETE, Map.of(
                "status", session.getStatus().name(), "startedAt", session.getStartedAt().toString(),
                "endedAt", String.valueOf(session.getEndedAt())), clock.instant()));
        var keys = jdbc.sql("select object_key from evidences where session_id = ?").param(sessionId).query(String.class).list();
        for (var table : CHILD_TABLES) jdbc.sql("delete from " + table + " where session_id = ?").param(sessionId).update();
        // 과제는 남기고 연결만 푼다
        jdbc.sql("update assignments set session_id = null where session_id = ?").param(sessionId).update();
        // 회차 알림은 팀의 멤버에게만 있다
        jdbc.sql("""
                delete from notifications
                where user_id in (select user_id from memberships where team_id = :teamId) and link like :link""")
                .param("teamId", session.getTeamId()).param("link", "/teams/%d/sessions/%d/%%".formatted(session.getTeamId(), sessionId)).update();
        jdbc.sql("delete from sessions where id = ?").param(sessionId).update();
        // 번호가 겹치지 않게 작은 번호부터 당긴다
        jdbc.sql("update sessions set number = number - 1 where team_id = ? and number > ? order by number")
                .params(session.getTeamId(), session.getNumber()).update();
        return keys;
    }
}
