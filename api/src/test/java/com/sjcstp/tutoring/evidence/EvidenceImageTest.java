package com.sjcstp.tutoring.evidence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sjcstp.tutoring.common.ApiException;
import java.awt.Color;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EvidenceImageTest {
    private static final List<String> LINES = List.of("2027.03.10(수) 10:00", "고양이 1회차");
    private final EvidenceImage image;

    EvidenceImageTest() throws Exception {
        image = new EvidenceImage();
    }

    /** 원본의 왼쪽 위(빨강)가 EXIF 방향대로 세웠을 때 어디로 가는지 */
    @ParameterizedTest
    @CsvSource({
        "1, 640, 480, LEFT_TOP", "2, 640, 480, RIGHT_TOP", "3, 640, 480, RIGHT_BOTTOM", "4, 640, 480, LEFT_BOTTOM",
        "5, 480, 640, LEFT_TOP", "6, 480, 640, RIGHT_TOP", "7, 480, 640, RIGHT_BOTTOM", "8, 480, 640, LEFT_BOTTOM",
    })
    void EXIF_방향대로_바로_세운다(int orientation, int width, int height, String corner) {
        var result = TestImages.read(image.process(TestImages.withExif(TestImages.jpeg(), orientation), LINES));
        assertThat(result.getWidth()).isEqualTo(width);
        assertThat(result.getHeight()).isEqualTo(height);
        // 아래쪽은 워터마크가 덮으므로 그 위를 본다
        var x = corner.startsWith("LEFT") ? width / 4 : width * 3 / 4;
        var y = corner.endsWith("TOP") ? height / 4 : height * 5 / 8;
        assertThat(new Color(result.getRGB(x, y)).getRed()).isGreaterThan(200);
        assertThat(new Color(result.getRGB(width - 1 - x, y)).getBlue()).isGreaterThan(200);
    }

    @Test
    void 메타데이터를_남기지_않는다() {
        var raw = TestImages.withExif(TestImages.jpeg(), 1);
        assertThat(new String(raw, StandardCharsets.ISO_8859_1)).contains("SECRETPHONE", "Exif");
        assertThat(new String(image.process(raw, LINES), StandardCharsets.ISO_8859_1)).doesNotContain("SECRETPHONE", "Exif");
    }

    @Test
    void 아래쪽에_워터마크를_넣는다() {
        var result = TestImages.read(image.process(TestImages.jpeg(), LINES));
        var white = 0;
        for (var x = 0; x < 640; x++) for (var y = 420; y < 480; y++) if (new Color(result.getRGB(x, y)).getRed() > 200) white++;
        assertThat(white).isGreaterThan(300);
        assertThat(new Color(result.getRGB(638, 478)).getBlue()).isLessThan(160);
    }

    @Test
    void 큰_세로_사진은_줄이고_비율을_지킨다() {
        var result = TestImages.read(image.process(TestImages.photo(4000, 6000, "jpg"), LINES));
        assertThat(result.getHeight()).isEqualTo(2560);
        assertThat(result.getWidth()).isBetween(1705, 1708);
    }

    @Test
    void 이미지가_아니거나_깨졌거나_픽셀이_너무_많으면_400_이다() {
        var truncated = Arrays.copyOf(TestImages.photo(200, 200, "png"), 60);
        for (var raw : List.of("<svg></svg>".getBytes(), new byte[] {1}, truncated,
                TestImages.pngClaiming(100_000, 100_000), TestImages.photo(640, 480, "gif"), TestImages.photo(10, 10, "png"))) {
            assertThatThrownBy(() -> image.process(raw, LINES)).isInstanceOfSatisfying(ApiException.class,
                    e -> assertThat(e.getCode()).isEqualTo("VALIDATION_FAILED"));
        }
    }

    @Test
    void 긴_팀명과_이모지도_그린다() {
        assertThat(image.process(TestImages.jpeg(), List.of("가".repeat(40) + "😀 12회차"))).isNotEmpty();
    }
}
