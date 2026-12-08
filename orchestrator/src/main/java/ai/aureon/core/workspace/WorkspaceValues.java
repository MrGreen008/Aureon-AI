package ai.aureon.core.workspace;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

final class WorkspaceValues {
    private WorkspaceValues() {}

    static ErrorResponseException problem(HttpStatus status, String code, String detail) {
        var body = ProblemDetail.forStatusAndDetail(status, detail);
        body.setProperty("code", code);
        return new ErrorResponseException(status, body, null);
    }

    static ErrorResponseException missing() {
        return problem(HttpStatus.NOT_FOUND, "not_found", "The requested item could not be found.");
    }

    static ErrorResponseException invalid(String detail) {
        return problem(HttpStatus.BAD_REQUEST, "invalid_request", detail);
    }

    static ErrorResponseException conflict(String detail) {
        return problem(HttpStatus.CONFLICT, "conflict", detail);
    }

    static String text(Object value) {
        return value instanceof String string ? string : "";
    }

    static Map<String, Object> object(Object value) {
        if (!(value instanceof Map<?, ?> data)) return Map.of();
        var copy = new java.util.LinkedHashMap<String, Object>();
        data.forEach((key, item) -> { if (key instanceof String name) copy.put(name, item); });
        return copy;
    }

    static List<Map<String, Object>> objects(Object value) {
        return value instanceof List<?> list ? list.stream().map(WorkspaceValues::object).toList() : List.of();
    }
}
