package pe.edu.utp.microcreditos.web;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import pe.edu.utp.microcreditos.record.PerfilCrediticioResponse;
import pe.edu.utp.microcreditos.service.PerfilClienteService;

@Controller
@RequiredArgsConstructor
public class PerfilWebController {

    private final PerfilClienteService perfilClienteService;

    @GetMapping("/app/perfiles")
    public String mostrarPerfil() {
        return "perfiles";
    }

    @SuppressWarnings("java:S3516")
    // La vista es fija por diseño MVC; el resultado variable se entrega en Model.
    @GetMapping("/app/perfiles/consultar")
    public String consultarPerfil(
            @RequestParam Long idCliente,
            Model model) {

        try {
            PerfilCrediticioResponse response =
                    perfilClienteService.obtenerPerfil(
                            idCliente
                    );

            model.addAttribute(
                    "perfilResultado",
                    response
            );
        } catch (RuntimeException exception) {
            model.addAttribute(
                    "error",
                    exception.getMessage()
            );
        }

        return "perfiles";
    }
}
