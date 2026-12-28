package com.sjcstp.tutoring.report;

/**
 * 신입생SW역량 튜티 소감문. 답변 칸은 튜티가 직접 쓰도록 비워 둔다.
 *
 * @param semester 제목에 쓰는 학기(예: 27-1). 모르면 null 이고 제목에서 뺀다
 */
public record EssayData(String semester, String teamName, Person tutee) {}
