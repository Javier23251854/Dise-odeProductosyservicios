package pe.edu.utp.microcreditos.credistock;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class WebController {

    @GetMapping({"/credistock", "/credistock/", "/credistock/index.html"})
    public String credistockDashboard() {
        return "credistock/index";
    }

    @GetMapping({"/onboarding", "/onboarding/", "/onboarding/index.html"})
    public String onboardingView() {
        return "onboarding/index";
    }
}
