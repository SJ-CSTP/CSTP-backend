package com.sjcstp.tutoring.program;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "program_checklist_items")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProgramChecklistItem {
    @Id
    private Long id;
    @Enumerated(EnumType.STRING)
    private ChecklistKey itemKey;
    private String label;
    private int sortOrder;
}
