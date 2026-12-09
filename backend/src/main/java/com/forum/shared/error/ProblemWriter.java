package com.forum.shared.error;

import com.forum.shared.i18n.MessageUtil;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.Map;

/**
 * Builds RFC 9457 problem bodies and writes them where {@code @RestControllerAdvice} cannot reach
 * (security entry points, interceptors). One shape for every error the API returns.
 */
@Component
public class ProblemWriter {

    private final MessageUtil messages;
    private final JsonMapper json;

    public ProblemWriter(MessageUtil messages, JsonMapper json) {
        this.messages = messages;
        this.json = json;
    }

    /**
     * {@code message} duplicates {@code detail}: the current frontend reads {@code message}.
     * {@code errors} maps field name to message for validation failures.
     */
    public ProblemDetail problem(HttpStatus status, String detail, Map<String, String> errors) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(status.getReasonPhrase());
        problem.setProperty("message", detail);
        if (!errors.isEmpty()) {
            problem.setProperty("errors", errors);
        }
        return problem;
    }

    public ProblemDetail problem(HttpStatus status, String detail) {
        return problem(status, detail, Map.of());
    }

    /** Resolves an i18n key (see {@link MessageUtil#resolveErrorMessage}) into the problem's detail. */
    public String text(String messageKey) {
        return messages.getMessage(messageKey, null);
    }

    public void write(HttpServletResponse response, HttpStatus status, String messageKey) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(json.writeValueAsString(problem(status, text(messageKey))));
    }
}
