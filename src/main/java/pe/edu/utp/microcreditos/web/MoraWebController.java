package pe.edu.utp.microcreditos.web;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import pe.edu.utp.microcreditos.record.MoraResponse;
import pe.edu.utp.microcreditos.service.MoraService;

@Controller
@RequiredArgsConstructor
public class MoraWebController {

    private static final String VIEW_MORAS = "moras";
    private static final String MODEL_MORA_RESULTADO =
            "moraResultado";
    private static final String MODEL_MENSAJE = "mensaje";
    private static final String MODEL_ERROR = "error";

    private final MoraService moraService;

    @GetMapping("/app/moras")
    public String mostrarMoras() {
        return VIEW_MORAS;
    }

    @SuppressWarnings("java:S3516")
    // La vista es fija por diseño MVC; el resultado variable se entrega en Model.
    @PostMapping("/app/moras/calcular")
    public String calcularMora(
            @RequestParam Long idCuota,
            Model model) {

        try {
            MoraResponse response =
                    moraService.calcularMoraDeCuota(
                            idCuota
                    );

            model.addAttribute(
                    MODEL_MORA_RESULTADO,
                    response
            );
            model.addAttribute(
                    MODEL_MENSAJE,
                    "Mora calculada correctamente."
            );
        } catch (RuntimeException exception) {
            model.addAttribute(
                    MODEL_ERROR,
                    exception.getMessage()
            );
        }

        return VIEW_MORAS;
    }

    @SuppressWarnings("java:S3516")
    // La vista es fija por diseño MVC; el resultado variable se entrega en Model.
    @PostMapping("/app/moras/condonar")
    public String condonarMora(
            @RequestParam Long idMora,
            Model model) {

        try {
            MoraResponse response =
                    moraService.condonarMora(
                            idMora
                    );

            model.addAttribute(
                    MODEL_MORA_RESULTADO,
                    response
            );
            model.addAttribute(
                    MODEL_MENSAJE,
                    "Mora condonada correctamente."
            );
        } catch (RuntimeException exception) {
            model.addAttribute(
                    MODEL_ERROR,
                    exception.getMessage()
            );
        }

        return VIEW_MORAS;
    }

    @SuppressWarnings("java:S3516")
    // La vista es fija por diseño MVC; el resultado variable se entrega en Model.
    @PostMapping("/app/moras/actualizar")
    public String actualizarMoras(Model model) {
        try {
            moraService.actualizarMoraDeCuotasVencidas();

            model.addAttribute(
                    MODEL_MENSAJE,
                    "Todas las cuotas vencidas fueron "
                            + "procesadas correctamente."
            );
        } catch (RuntimeException exception) {
            model.addAttribute(
                    MODEL_ERROR,
                    exception.getMessage()
            );
        }

        return VIEW_MORAS;
    }
}
