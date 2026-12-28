package com.sjcstp.tutoring.auth.portal;

/** 포털에서 확인한 재학생. 학년은 모르면 null */
public record PortalStudent(String name, String studentId, String department, Integer grade) {}
