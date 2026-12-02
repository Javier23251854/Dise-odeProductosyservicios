package pe.edu.utp.microcreditos.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class LoginWebController {

    @GetMapping("/login")
    public String mostrarLogin() {
        return "login";
    }

    @GetMapping("/acceso-denegado")
    public String accesoDenegado(Model model) {
        model.addAttribute(
                "error",
                "Tu usuario no tiene permisos "
                        + "para acceder a este módulo."
        );

        return "acceso-denegado";
    }
}
