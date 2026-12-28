package com.sjcstp.tutoring.report;

/** 센터 양식(docx) 생성. 구현은 스레드 안전해야 한다. */
public interface ReportGenerator {
    byte[] weekly(WeeklyReportData data);

    byte[] result(ResultReportData data);

    byte[] essay(EssayData data);
}
