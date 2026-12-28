package com.sjcstp.tutoring.assignment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "test_cases")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TestCase {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long assignmentId;
    private int position;
    @Column(columnDefinition = "mediumtext")
    private String input;
    @Column(columnDefinition = "mediumtext")
    private String expectedOutput;
    private boolean hidden;

    public TestCase(long assignmentId, int position, String input, String expectedOutput, boolean hidden) {
        this.assignmentId = assignmentId;
        this.position = position;
        this.input = input;
        this.expectedOutput = expectedOutput;
        this.hidden = hidden;
    }
}
