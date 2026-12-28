package com.sjcstp.tutoring.reporting;

import static org.assertj.core.api.Assertions.assertThat;

import com.sjcstp.tutoring.assignment.AssignmentType;
import com.sjcstp.tutoring.reporting.ReportDtos.EvaluationSource;
import java.util.List;
import org.junit.jupiter.api.Test;

class EvaluationDraftsTest {
    private static String draft(String comment) {
        return EvaluationDrafts.text(List.of(new EvaluationSource(1, "a", AssignmentType.MANUAL, true, 8, 10, comment, null, null)));
    }

    /** 활동평가는 1000자까지라 더 길면 초안을 그대로 저장할 수 없다. */
    @Test
    void 초안은_1000자까지이고_글자가_깨지지_않는다() {
        var head = "a: 8/10점. ";
        assertThat(draft("가".repeat(1000))).hasSize(1000);
        assertThat(draft("가".repeat(1000 - head.length()))).hasSize(1000).endsWith("가");
        // 이모지는 두 칸이라 1000번째 칸이 이모지 가운데일 수 있다
        for (var pad : List.of("", "가")) {
            var text = draft(pad + "😀".repeat(500));
            assertThat(text.length()).isBetween(999, 1000);
            assertThat(text).endsWith("😀");
        }
    }
}
