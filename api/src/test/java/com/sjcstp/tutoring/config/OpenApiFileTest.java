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

    /** 화면이 이 문서로 타입을 만든다. */
    @Test
    void 응답의_필수와_널_가능_여부가_나온다() {
        var schemas = get("/v3/api-docs", null).body().get("components").get("schemas");
        var session = schemas.get("SessionResponse");
        assertThat(session.get("required").toString()).contains("\"id\"", "\"endedAt\"", "\"place\"").doesNotContain("attendanceCode");
        assertThat(session.get("properties").get("endedAt").get("type").toString()).contains("\"string\"", "\"null\"");
        assertThat(session.get("properties").get("startedAt").get("type").asString()).isEqualTo("string");
        assertThat(session.get("properties").get("place").get("oneOf").toString()).contains("/Place", "\"null\"");
        assertThat(schemas.get("SubmissionResponse").get("properties").get("verdict").get("enum").toString()).contains("ACCEPTED", "null");
        for (var s : schemas.properties()) {
            if (!s.getKey().matches(".*(Request|Input)")) assertThat(s.getValue().path("required")).as(s.getKey()).isNotEmpty();
        }
    }

    @Test
    void 증빙_업로드는_모두_multipart_로_적는다() {
        var add = get("/v3/api-docs", null).body().get("paths").get("/api/sessions/{sessionId}/evidences").get("post");
        assertThat(add.get("parameters")).hasSize(1);
        var form = add.get("requestBody").get("content").get("multipart/form-data").get("schema");
        if (form.has("$ref")) form = get("/v3/api-docs", null).body().at(form.get("$ref").asString().substring(1));
        assertThat(form.get("properties").propertyNames()).containsExactlyInAnyOrder("kind", "source", "image");
        assertThat(form.get("properties").get("image").get("format").asString()).isEqualTo("binary");
        assertThat(form.get("required").toString()).contains("kind", "source", "image");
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
