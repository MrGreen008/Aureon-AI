package ai.aureon.core.workspace;

import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Component
class WorkspaceJson {
    private static final TypeReference<Map<String, Object>> OBJECT = new TypeReference<>() {};
    private final ObjectMapper mapper;

    WorkspaceJson(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    String write(Object value) {
        return mapper.writeValueAsString(value);
    }

    Map<String, Object> read(String value) {
        return value == null ? Map.of() : mapper.readValue(value, OBJECT);
    }

    Map<String, Object> read(byte[] value) {
        return value == null ? Map.of() : mapper.readValue(value, OBJECT);
    }
}
