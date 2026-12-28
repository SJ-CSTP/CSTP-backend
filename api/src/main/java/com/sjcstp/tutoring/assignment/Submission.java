package com.sjcstp.tutoring.assignment;

import com.sjcstp.tutoring.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "submissions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Submission {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long assignmentId;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;
    private Instant submittedAt;
    private boolean late;
    private Integer score;
    /** 튜터가 점수를 넣었는지. true 면 늦게 온 자동채점 결과가 점수를 바꾸지 않는다. */
    private boolean graded;
    @Column(columnDefinition = "text")
    private String comment;
    private String language;
    @Column(columnDefinition = "mediumtext")
    private String code;
    /** 파일 제출이면 null */
    @Enumerated(EnumType.STRING)
    private Verdict verdict;
    @Column(columnDefinition = "text")
    private String compileMessage;
    /** 지금 채점 시도. 다른 값을 가진 채점 이벤트는 버린다. */
    @JdbcTypeCode(SqlTypes.CHAR)
    private String jobId;
    private int attempts;
    /** 제출했거나 다시 채점을 누른 시각 */
    private Instant queuedAt;
    private Instant startedAt;
    private Instant judgedAt;

    public static Submission ofFiles(Assignment assignment, User user, Instant now) {
        return new Submission(assignment, user, now);
    }

    public static Submission ofCode(Assignment assignment, User user, String language, String code, Instant now) {
        var s = new Submission(assignment, user, now);
        s.language = language;
        s.code = code;
        s.requestJudge(now);
        return s;
    }

    private Submission(Assignment assignment, User user, Instant now) {
        this.assignmentId = assignment.getId();
        this.user = user;
        this.submittedAt = now;
        this.late = now.isAfter(assignment.getDueAt());
    }

    /** 처음부터 채점한다. 제출 시각과 지각 여부는 그대로다. */
    public void requestJudge(Instant now) {
        queuedAt = now;
        attempts = 0;
        judgedAt = null;
        retryJudge();
    }

    public void retryJudge() {
        jobId = UUID.randomUUID().toString();
        attempts++;
        startedAt = null;
        verdict = Verdict.PENDING;
    }

    public void startJudge(Instant now) {
        verdict = Verdict.JUDGING;
        startedAt = now;
    }

    public void finishJudge(Verdict verdict, String compileMessage, Integer score, Instant now) {
        this.verdict = verdict;
        this.compileMessage = compileMessage;
        this.judgedAt = now;
        if (!graded) this.score = score;
    }

    public void grade(int score, String comment) {
        this.score = score;
        this.comment = comment;
        this.graded = true;
    }

    public boolean isJudging() {
        return verdict == Verdict.PENDING || verdict == Verdict.JUDGING;
    }
}
