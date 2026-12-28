package com.sjcstp.tutoring.assignment;

import static org.assertj.core.api.Assertions.assertThat;

import com.sjcstp.tutoring.evidence.TestImages;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class FileTypeTest {
    @Test
    void 내용으로_종류를_정한다() {
        assertThat(FileType.of(TestImages.jpeg())).contains("image/jpeg");
        assertThat(FileType.of(TestImages.photo(10, 10, "png"))).contains("image/png");
        assertThat(FileType.of(TestImages.photo(10, 10, "gif"))).contains("image/gif");
        assertThat(FileType.of(bytes("RIFF1234WEBPVP8 "))).contains("image/webp");
        assertThat(FileType.of(bytes("\0\0\0 ftypheic"))).contains("image/heic");
        assertThat(FileType.of(bytes("%PDF-1.4"))).contains("application/pdf");
        for (var other : new String[] {"", "%PD", "RIFF1234AVI ", "\0\0\0 ftypmp42", "<?xml", "PK\u0003\u0004"}) {
            assertThat(FileType.of(bytes(other))).isEmpty();
        }
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }
}
