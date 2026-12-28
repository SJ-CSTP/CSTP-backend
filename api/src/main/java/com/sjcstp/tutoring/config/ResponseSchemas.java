package com.sjcstp.tutoring.config;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverter;
import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.media.JsonSchema;
import io.swagger.v3.oas.models.media.Schema;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * 응답 record 의 칸을 문서에 정확히 적는다. 없을 수 있는 칸(@JsonInclude) 말고는 모두 필수이고, @Nullable 이면 null 이 올 수 있다.
 * 요청은 검사 애너테이션이 필수 여부를 정하므로 건드리지 않는다.
 */
@Component
class ResponseSchemas implements ModelConverter {
    @Override
    public Schema<?> resolve(AnnotatedType type, ModelConverterContext context, Iterator<ModelConverter> chain) {
        if (!chain.hasNext()) return null;
        var resolved = chain.next().resolve(type, context, chain);
        var raw = Json.mapper().constructType(type.getType()).getRawClass();
        if (raw.isRecord() && !raw.getSimpleName().matches(".*(Request|Input)")) {
            var model = context.getDefinedModels().get(raw.getSimpleName());
            if (model != null && model.getProperties() != null) describe(raw.getRecordComponents(), model);
        }
        return resolved;
    }

    private static void describe(RecordComponent[] components, Schema<?> model) {
        var required = new ArrayList<String>();
        for (var c : components) {
            if (!c.getAccessor().isAnnotationPresent(JsonInclude.class)) required.add(c.getName());
            if (c.getAnnotatedType().isAnnotationPresent(Nullable.class)) {
                model.getProperties().computeIfPresent(c.getName(), (name, property) -> nullable(property));
            }
        }
        model.setRequired(required);
    }

    @SuppressWarnings("unchecked")
    private static Schema<?> nullable(Schema<?> property) {
        if (property.getOneOf() != null) return property;
        if (property.get$ref() != null) {
            var none = new JsonSchema();
            none.setTypes(new LinkedHashSet<>(List.of("null")));
            var either = new JsonSchema();
            either.setOneOf(List.of(property, none));
            return either;
        }
        var types = new LinkedHashSet<>(property.getTypes());
        types.add("null");
        property.setTypes(types);
        if (property.getEnum() != null && !property.getEnum().contains(null)) {
            var values = new ArrayList<Object>(property.getEnum());
            values.add(null);
            ((Schema<Object>) property).setEnum(values);
        }
        return property;
    }
}
