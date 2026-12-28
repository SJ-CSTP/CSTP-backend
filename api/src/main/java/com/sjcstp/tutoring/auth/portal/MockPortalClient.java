package com.sjcstp.tutoring.auth.portal;

/** 개발용. 화면의 목 서버(mocks/handlers.ts)와 같은 규칙이다. */
class MockPortalClient implements PortalClient {
    @Override
    public PortalStudent verify(String studentId, String password) {
        if (password.length() < 4) throw PortalErrors.authFailed();
        return new PortalStudent("신규학생", studentId, "컴퓨터공학과", null);
    }
}
