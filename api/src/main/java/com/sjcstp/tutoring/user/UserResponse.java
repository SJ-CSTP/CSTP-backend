package com.sjcstp.tutoring.user;

import org.jspecify.annotations.Nullable;

public record UserResponse(long id, String loginId, String name, String studentId, String department, @Nullable Integer grade) {
    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getLoginId(), u.getName(), u.getStudentId(), u.getDepartment(), u.getGrade());
    }
}
