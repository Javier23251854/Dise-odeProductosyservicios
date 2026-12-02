package pe.edu.utp.microcreditos.config.security;

import jakarta.servlet.http.HttpServletResponse;
import pe.edu.utp.microcreditos.config.TimeConfig;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;

final class SecurityErrorResponseWriter {

    private SecurityErrorResponseWriter() {
        // Clase utilitaria: no debe instanciarse.
    }

    static void write(
            HttpServletResponse response,
            int status,
            String error,
            String message,
            String path) throws IOException {

        response.setStatus(status);
        response.setCharacterEncoding(
                StandardCharsets.UTF_8.name()
        );
        response.setContentType(
                "application/json;charset=UTF-8"
        );

        String json = """
                {
                  "timestamp": "%s",
                  "status": %d,
                  "error": "%s",
                  "message": "%s",
                  "path": "%s",
                  "errors": {}
                }
                """.formatted(
                OffsetDateTime.now(TimeConfig.ZONA_NEGOCIO),
                status,
                escape(error),
                escape(message),
                escape(path)
        );

        response.getWriter().write(json);
        response.getWriter().flush();
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }

        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}
