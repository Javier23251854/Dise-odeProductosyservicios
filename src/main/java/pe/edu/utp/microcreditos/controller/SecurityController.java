package pe.edu.utp.microcreditos.controller;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Entrega el token CSRF necesario para operaciones POST, PUT, PATCH
 * y DELETE realizadas por clientes web.
 */
@RestController
@RequestMapping("/api/security")
public class SecurityController {

    @GetMapping("/csrf")
    public Map<String, String> obtenerCsrfToken(
            CsrfToken csrfToken) {

        return Map.of(
                "headerName",
                csrfToken.getHeaderName(),
                "parameterName",
                csrfToken.getParameterName(),
                "token",
                csrfToken.getToken()
        );
    }
}
