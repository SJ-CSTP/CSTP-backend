package com.sjcstp.tutoring.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.sjcstp.tutoring.support.IntegrationTest;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** 레포의 openapi.json 이 코드와 같은지 본다. 고치려면 ./gradlew :api:test --tests '*OpenApiFileTest' -Dopenapi.update=true */
class OpenApiFileTest extends IntegrationTest {
    @Test
    void 파일이_코드와_같다() throws IOException {
        var file = Path.of(System.getProperty("openapi.file"));
        var actual = get("/v3/api-docs", null).body();
        if (Boolean.getBoolean("openapi.update")) {
            var pretty = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();
            Files.writeString(file, pretty.writeValueAsString(actual) + "\n");
        }
        assertThat(mapper.readTree(Files.readString(file)))
                .as("openapi.json 이 코드와 다릅니다. -Dopenapi.update=true 로 다시 만들어 주세요.").isEqualTo(actual);
    }

    @Test
    void operationId_가_겹치지_않는다() {
        var ids = new HashSet<String>();
        for (var path : get("/v3/api-docs", null).body().get("paths")) {
            for (var operation : path) {
                var id = operation.get("operationId").asString();
                assertThat(id).doesNotMatch(".*_\\d+$");
                assertThat(ids.add(id)).as(id).isTrue();
            }
        }
        assertThat(ids).hasSizeGreaterThan(40);
    }
}
