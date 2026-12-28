package com.sjcstp.tutoring.compliance;

import com.sjcstp.tutoring.program.ChecklistKey;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "team_checklist")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TeamChecklistItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long teamId;
    @Enumerated(EnumType.STRING)
    private ChecklistKey itemKey;
    private boolean done;
    private Instant updatedAt;

    public TeamChecklistItem(long teamId, ChecklistKey itemKey) {
        this.teamId = teamId;
        this.itemKey = itemKey;
    }

    public TeamChecklistItem mark(boolean done, Instant now) {
        this.done = done;
        this.updatedAt = now;
        return this;
    }
}
