package com.sjcstp.tutoring.user;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String loginId;
    private String passwordHash;
    private String name;
    private String studentId;
    private String department;
    /** 모르면 null */
    @Setter
    private Integer grade;
    private Instant createdAt;

    public User(String loginId, String passwordHash, String name, String studentId, String department, Integer grade, Instant createdAt) {
        this.loginId = loginId;
        this.passwordHash = passwordHash;
        this.name = name;
        this.studentId = studentId;
        this.department = department;
        this.grade = grade;
        this.createdAt = createdAt;
    }
}
