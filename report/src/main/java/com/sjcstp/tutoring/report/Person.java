package com.sjcstp.tutoring.report;

/** 보고서에 적는 구성원. 학년은 모르면 null 이고 칸을 비운다. */
public record Person(String name, String studentId, String department, Integer grade) {}
