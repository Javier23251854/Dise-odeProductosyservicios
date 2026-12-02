package pe.edu.utp.microcreditos.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class DashboardWebController {

    @GetMapping("/")
    public String redirigirInicio() {
        return "redirect:/app";
    }

    @GetMapping("/app")
    public String mostrarDashboard() {
        return "dashboard";
    }
}
