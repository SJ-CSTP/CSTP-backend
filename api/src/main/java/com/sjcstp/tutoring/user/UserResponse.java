package com.sjcstp.tutoring.user;

public record UserResponse(long id, String loginId, String name, String studentId, String department, Integer grade) {
    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getLoginId(), u.getName(), u.getStudentId(), u.getDepartment(), u.getGrade());
    }
}
