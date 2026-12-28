package com.sjcstp.tutoring.reporting;

import com.sjcstp.tutoring.config.TimeConfig;
import com.sjcstp.tutoring.program.ProgramType;
import java.time.Instant;

/** 센터 원본 파일명 규칙(설계 8절). */
final class ReportFileName {
    static String weekly(ProgramType program, Integer teamNumber, String teamName, int sessionNumber, Instant date) {
        return clean(program == ProgramType.FRESHMAN_SW
                ? "[%s] %s %d주차 주간학습보고서.docx".formatted(teamName, freshmanTitle(date), sessionNumber)
                : "%s[%s]%d회차.docx".formatted(teamNumber == null ? "" : teamNumber, teamName, sessionNumber));
    }

    static String result(ProgramType program, String teamName, Instant date) {
        return clean(program == ProgramType.FRESHMAN_SW
                ? "[%s] %s 결과보고서.docx".formatted(teamName, freshmanTitle(date))
                : "[%s]창의나눔튜터링_결과보고서(튜터용).docx".formatted(teamName));
    }

    static String essay(String teamName, String tuteeName, Instant date) {
        return clean("[%s] %s_%s 튜티 소감문.docx".formatted(teamName, tuteeName, freshmanTitle(date)));
    }

    /** 3~8월은 그해 1학기, 9~2월은 2학기(1, 2월은 지난해 2학기). 예: 27-1 */
    static String semester(Instant date) {
        var d = date.atZone(TimeConfig.SEOUL);
        var month = d.getMonthValue();
        return "%02d-%d".formatted((d.getYear() - (month <= 2 ? 1 : 0)) % 100, month >= 3 && month <= 8 ? 1 : 2);
    }

    private static String freshmanTitle(Instant date) {
        return semester(date) + " 창의나눔튜터링(신입생SW역량)";
    }

    /** 팀명에 들어 있을 수 있는, 파일 이름에 쓸 수 없는 문자를 바꾼다. */
    private static String clean(String name) {
        return name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
    }

    private ReportFileName() {}
}
