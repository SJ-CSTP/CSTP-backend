package com.sjcstp.tutoring.assignment;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Set;

/** 올린 파일의 종류를 이름이나 요청 헤더가 아니라 앞부분 내용으로 정한다. */
final class FileType {
    static final int HEAD = 16;
    private static final Set<String> HEIF_BRANDS = Set.of("heic", "heix", "hevc", "heif", "mif1", "msf1");

    static Optional<String> of(byte[] head) {
        var s = new String(head, StandardCharsets.ISO_8859_1);
        if (s.startsWith("\u00FF\u00D8\u00FF")) return Optional.of("image/jpeg");
        if (s.startsWith("\u0089PNG\r\n\u001A\n")) return Optional.of("image/png");
        if (s.startsWith("GIF87a") || s.startsWith("GIF89a")) return Optional.of("image/gif");
        if (s.startsWith("RIFF") && s.startsWith("WEBP", 8)) return Optional.of("image/webp");
        if (s.startsWith("ftyp", 4) && s.length() >= 12 && HEIF_BRANDS.contains(s.substring(8, 12))) return Optional.of("image/heic");
        if (s.startsWith("%PDF-")) return Optional.of("application/pdf");
        return Optional.empty();
    }

    private FileType() {}
}
