package com.sjcstp.tutoring.program;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 학기별 프로그램 이수 기준. */
@Entity
@Table(name = "programs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Program {
    @Id
    private Long id;
    private Long semesterId;
    @Enumerated(EnumType.STRING)
    private ProgramType program;
    private String label;
    private boolean requiresTuteeEvaluation;
    private int sortOrder;
    @OneToMany
    @JoinColumn(name = "program_id")
    @OrderBy("id")
    private List<ProgramTrack> tracks;
    @OneToMany
    @JoinColumn(name = "program_id")
    @OrderBy("sortOrder")
    private List<ProgramChecklistItem> checklist;
}
