package com.sjcstp.tutoring.common;

import java.util.regex.Pattern;

/** 한 줄 입력값 정리. 요청 record 의 생성자에서 불러 검사와 저장이 같은 값을 보게 한다. */
public final class InputText {
    private static final String INVISIBLE = "[\\s\\p{Z}\\p{Cc}\\p{Cf}]+";
    private static final Pattern EDGES = Pattern.compile("^" + INVISIBLE + "|" + INVISIBLE + "$");

    /** 앞뒤의 공백, 제어 문자, 보이지 않는 문자를 뗀다. null 은 그대로 */
    public static String clean(String s) {
        return s == null ? null : EDGES.matcher(s).replaceAll("");
    }

    private InputText() {}
}
