package com.sjcstp.tutoring.program;

import com.sjcstp.tutoring.config.TimeConfig;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProgramService {
    private final SemesterRepository semesters;
    private final ProgramRepository programs;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<ProgramResponse> current() {
        return programs.findBySemesterIdOrderBySortOrder(currentSemester().getId()).stream().map(ProgramResponse::from).toList();
    }

    /** 오늘이 속한 학기. 방학이면 가장 가까운 다음 학기, 다음 학기가 없으면 마지막 학기 */
    public Semester currentSemester() {
        var today = LocalDate.now(clock.withZone(TimeConfig.SEOUL));
        var sorted = semesters.findAll().stream().sorted(Comparator.comparing(Semester::getStartsOn)).toList();
        return sorted.stream().filter(s -> !s.getEndsOn().isBefore(today)).findFirst().orElseGet(sorted::getLast);
    }
}
