package com.sjcstp.tutoring.reporting;

import com.sjcstp.tutoring.common.LoginUser;
import com.sjcstp.tutoring.reporting.ReportDocxService.Document;
import com.sjcstp.tutoring.reporting.ReportDtos.ResultReportResponse;
import com.sjcstp.tutoring.reporting.ReportDtos.WeeklyReportRequest;
import com.sjcstp.tutoring.reporting.ReportDtos.WeeklyReportResponse;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
class ReportController {
    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    private final WeeklyReportService weekly;
    private final ResultReportService results;
    private final ReportDocxService documents;

    @GetMapping("/sessions/{sessionId}/weekly-report")
    WeeklyReportResponse getWeekly(@LoginUser long userId, @PathVariable long sessionId) {
        return weekly.get(sessionId, userId);
    }

    @PutMapping("/sessions/{sessionId}/weekly-report")
    WeeklyReportResponse saveWeekly(@LoginUser long userId, @PathVariable long sessionId, @Valid @RequestBody WeeklyReportRequest request) {
        return weekly.save(sessionId, request, userId);
    }

    @PostMapping("/sessions/{sessionId}/weekly-report/submit")
    WeeklyReportResponse submitWeekly(@LoginUser long userId, @PathVariable long sessionId) {
        return weekly.submit(sessionId, userId);
    }

    @PostMapping("/sessions/{sessionId}/weekly-report/reopen")
    WeeklyReportResponse reopenWeekly(@LoginUser long userId, @PathVariable long sessionId) {
        return weekly.reopen(sessionId, userId);
    }

    @GetMapping(path = "/sessions/{sessionId}/weekly-report/docx", produces = DOCX)
    ResponseEntity<byte[]> weeklyDocx(@LoginUser long userId, @PathVariable long sessionId) {
        return attachment(documents.weekly(sessionId, userId));
    }

    @GetMapping("/teams/{teamId}/result-report")
    ResultReportResponse getResult(@LoginUser long userId, @PathVariable long teamId) {
        return results.load(teamId, userId).view();
    }

    @GetMapping(path = "/teams/{teamId}/result-report/docx", produces = DOCX)
    ResponseEntity<byte[]> resultDocx(@LoginUser long userId, @PathVariable long teamId) {
        return attachment(documents.result(teamId, userId));
    }

    @GetMapping(path = "/teams/{teamId}/essay/docx", produces = DOCX)
    ResponseEntity<byte[]> essayDocx(@LoginUser long userId, @PathVariable long teamId) {
        return attachment(documents.essay(teamId, userId));
    }

    /** 한글 이름은 filename* 로 보낸다. 특수문자는 모두 % 로 바뀌므로 헤더를 끊을 수 없다. */
    private static ResponseEntity<byte[]> attachment(Document document) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(document.fileName(), StandardCharsets.UTF_8).build().toString())
                .body(document.body());
    }
}
