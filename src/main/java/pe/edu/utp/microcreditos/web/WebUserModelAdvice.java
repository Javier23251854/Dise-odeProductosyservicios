package pe.edu.utp.microcreditos.web;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice(
        annotations = Controller.class,
        basePackages = "pe.edu.utp.microcreditos.web"
)
public class WebUserModelAdvice {

    @ModelAttribute
    public void agregarDatosDelUsuario(
            Authentication authentication,
            Model model) {

        boolean autenticado =
                authentication != null
                        && authentication.isAuthenticated()
                        && !(authentication instanceof
                        AnonymousAuthenticationToken);

        boolean admin =
                tieneRol(authentication, "ROLE_ADMIN");

        boolean analista =
                tieneRol(authentication, "ROLE_ANALISTA");

        boolean caja =
                tieneRol(authentication, "ROLE_CAJA");

        boolean cobranza =
                tieneRol(authentication, "ROLE_COBRANZA");

        model.addAttribute(
                "usuarioActual",
                autenticado
                        ? authentication.getName()
                        : ""
        );
        model.addAttribute("esAdmin", admin);
        model.addAttribute("esAnalista", analista);
        model.addAttribute("esCaja", caja);
        model.addAttribute("esCobranza", cobranza);
        model.addAttribute(
                "puedeClientes",
                admin || analista
        );
        model.addAttribute(
                "puedePagos",
                admin || caja
        );
        model.addAttribute(
                "puedeMoras",
                admin || cobranza
        );
        model.addAttribute(
                "puedeCreditos",
                autenticado
        );
    }

    private boolean tieneRol(
            Authentication authentication,
            String rol) {

        if (authentication == null) {
            return false;
        }

        return authentication.getAuthorities()
                .stream()
                .anyMatch(authority ->
                        rol.equals(
                                authority.getAuthority()
                        )
                );
    }
}
