package com.sjcstp.tutoring.reporting;

import static org.assertj.core.api.Assertions.assertThat;

import com.sjcstp.tutoring.program.ProgramType;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ReportFileNameTest {
    private static final Instant DATE = Instant.parse("2027-03-10T01:00:00Z");

    @ParameterizedTest
    @CsvSource({
        "2027-02-28T14:59:59Z, 26-2", "2027-02-28T15:00:00Z, 27-1", "2027-08-31T14:59:59Z, 27-1", "2027-08-31T15:00:00Z, 27-2",
        "2027-12-31T15:00:00Z, 27-2", "2028-01-31T15:00:00Z, 27-2",
    })
    void 학기는_서울_날짜로_정한다(String at, String semester) {
        assertThat(ReportFileName.semester(Instant.parse(at))).isEqualTo(semester);
    }

    @Test
    void 양식별_파일명() {
        assertThat(ReportFileName.weekly(ProgramType.STUDENT_LEARNING, 3, "고양이", 4, DATE)).isEqualTo("3[고양이]4회차.docx");
        assertThat(ReportFileName.weekly(ProgramType.STUDENT_LEARNING, null, "고양이", 4, DATE)).isEqualTo("[고양이]4회차.docx");
        assertThat(ReportFileName.weekly(ProgramType.FRESHMAN_SW, 3, "고양이", 4, DATE))
                .isEqualTo("[고양이] 27-1 창의나눔튜터링(신입생SW역량) 4주차 주간학습보고서.docx");
        assertThat(ReportFileName.result(ProgramType.STUDENT_LEARNING, "고양이", DATE)).isEqualTo("[고양이]창의나눔튜터링_결과보고서(튜터용).docx");
        assertThat(ReportFileName.result(ProgramType.FRESHMAN_SW, "고양이", DATE)).isEqualTo("[고양이] 27-1 창의나눔튜터링(신입생SW역량) 결과보고서.docx");
        assertThat(ReportFileName.essay("고양이", "박튜티", DATE)).isEqualTo("[고양이] 박튜티_27-1 창의나눔튜터링(신입생SW역량) 튜티 소감문.docx");
    }

    @Test
    void 파일_이름에_쓸_수_없는_문자를_바꾼다() {
        assertThat(ReportFileName.result(ProgramType.STUDENT_LEARNING, "../a\\b:\"c\"\r\nX", DATE))
                .isEqualTo("[.._a_b__c___X]창의나눔튜터링_결과보고서(튜터용).docx");
    }
}
