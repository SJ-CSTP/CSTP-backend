package com.sjcstp.tutoring.support;

import static org.assertj.core.api.Assertions.assertThat;

import org.springframework.util.AntPathMatcher;
import tools.jackson.databind.JsonNode;

/** 실제 응답이 openapi.json 에 적은 필수, 널 가능 여부와 맞는지 본다. 모든 통합 테스트의 응답에 쓴다. */
final class ApiDocs {
    private static final AntPathMatcher PATHS = new AntPathMatcher();
    private final JsonNode docs;

    ApiDocs(JsonNode docs) {
        this.docs = docs;
    }

    void check(String method, String path, int status, JsonNode body) {
        for (var entry : docs.get("paths").properties()) {
            var schema = entry.getValue().path(method.toLowerCase()).path("responses").path(String.valueOf(status)).path("content")
                    .path("application/json").path("schema");
            if (!schema.isMissingNode() && PATHS.match(entry.getKey(), path)) {
                check(schema, body, method + " " + entry.getKey());
                return;
            }
        }
    }

    private void check(JsonNode schema, JsonNode value, String at) {
        if (schema.has("oneOf")) {
            if (!value.isNull()) check(schema.get("oneOf").get(0), value, at);
            return;
        }
        if (schema.has("$ref")) {
            var name = schema.get("$ref").asString();
            check(docs.get("components").get("schemas").get(name.substring(name.lastIndexOf('/') + 1)), value, at);
            return;
        }
        if (value.isNull()) {
            assertThat(schema.get("type").toString()).as("%s 의 값이 null", at).contains("\"null\"");
        } else if (value.isArray()) {
            for (var item : value) check(schema.get("items"), item, at + "[]");
        } else if (value.isObject()) {
            for (var name : schema.path("required")) assertThat(value.has(name.asString())).as("%s.%s 이 있어야 함", at, name.asString()).isTrue();
            for (var p : value.properties()) {
                assertThat(schema.path("properties").has(p.getKey())).as("%s.%s 이 문서에 있어야 함", at, p.getKey()).isTrue();
                check(schema.get("properties").get(p.getKey()), p.getValue(), at + "." + p.getKey());
            }
        }
    }
}
