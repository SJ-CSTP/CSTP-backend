package com.sjcstp.tutoring.assignment;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "submission_files")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SubmissionFile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long submissionId;
    private int position;
    private String name;
    private String contentType;
    private long sizeBytes;
    private String objectKey;

    public SubmissionFile(long submissionId, int position, String name, String contentType, long sizeBytes, String objectKey) {
        this.submissionId = submissionId;
        this.position = position;
        this.name = name;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.objectKey = objectKey;
    }
}
