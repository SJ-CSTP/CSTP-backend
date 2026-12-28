package com.sjcstp.tutoring.assignment;

/** 코드 제출의 채점 상태. PENDING, JUDGING 뒤는 채점 큐의 JudgeVerdict 와 이름이 같다. */
public enum Verdict {
    PENDING,
    JUDGING,
    ACCEPTED,
    WRONG_ANSWER,
    COMPILE_ERROR,
    RUNTIME_ERROR,
    TIME_LIMIT_EXCEEDED,
    MEMORY_LIMIT_EXCEEDED,
    OUTPUT_LIMIT_EXCEEDED,
    /** 채점 환경 문제. 점수가 없고 다시 채점할 수 있다. */
    SYSTEM_ERROR
}
