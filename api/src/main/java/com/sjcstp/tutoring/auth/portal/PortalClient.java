package com.sjcstp.tutoring.auth.portal;

/** 재학생 1회 확인. 비밀번호는 저장하거나 로그에 남기지 않는다. */
public interface PortalClient {
    /** 확인에 실패하면 ApiException 을 던진다. studentId 는 숫자 8자리다. */
    PortalStudent verify(String studentId, String password);
}
