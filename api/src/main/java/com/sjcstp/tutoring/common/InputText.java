package com.sjcstp.tutoring.common;

/** 한 줄 입력값 정리. 요청 record 의 생성자에서 불러 검사와 저장이 같은 값을 보게 한다. */
public final class InputText {
    /** 앞뒤의 공백, 제어 문자, 보이지 않는 문자를 뗀다. null 은 그대로 */
    public static String clean(String s) {
        if (s == null) return null;
        // 정규식은 가운데 공백이 길면 길이의 제곱만큼 걸려서 직접 훑는다
        var start = 0;
        while (start < s.length() && invisible(s.codePointAt(start))) start += Character.charCount(s.codePointAt(start));
        var end = s.length();
        while (end > start && invisible(s.codePointBefore(end))) end -= Character.charCount(s.codePointBefore(end));
        return s.substring(start, end);
    }

    private static boolean invisible(int c) {
        var type = Character.getType(c);
        return type == Character.CONTROL || type == Character.FORMAT || Character.isSpaceChar(c);
    }

    private InputText() {}
}
