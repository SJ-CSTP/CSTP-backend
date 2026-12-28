package com.sjcstp.tutoring.program;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 학기. 날짜는 Asia/Seoul 기준이고 운영자가 DB 에서 고친다. */
@Entity
@Table(name = "semesters")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Semester {
    @Id
    private Long id;
    private String code;
    private LocalDate startsOn;
    private LocalDate endsOn;
}
