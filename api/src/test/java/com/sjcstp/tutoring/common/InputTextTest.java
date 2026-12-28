package com.sjcstp.tutoring.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class InputTextTest {
    @Test
    void 앞뒤의_보이지_않는_문자만_뗀다() {
        assertThat(InputText.clean(null)).isNull();
        assertThat(InputText.clean("")).isEmpty();
        assertThat(InputText.clean("\u0000\u200b\u3000\u00a0\u0085\t\r\n")).isEmpty();
        assertThat(InputText.clean("\ufeff 가 나\u0000다\u200b\n")).isEqualTo("가 나\u0000다");
        // 이모지(서로게이트)와 보이지 않는 보충 문자(U+E0001)
        assertThat(InputText.clean("\udb40\udc01😀 \udb40\udc01")).isEqualTo("😀");
    }

    /** 요청 본문은 수 MB 까지 올 수 있다. */
    @Test
    void 가운데_공백이_아주_길어도_금방_끝난다() {
        var text = "a" + " ".repeat(5_000_000) + "a";
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> assertThat(InputText.clean(text)).hasSameSizeAs(text));
    }
}
