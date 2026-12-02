package pe.edu.utp.microcreditos.web;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import pe.edu.utp.microcreditos.record.CreditoResponse;
import pe.edu.utp.microcreditos.service.CreditoService;

import java.util.List;

@Controller
@RequiredArgsConstructor
public class CreditoWebController {

    private final CreditoService creditoService;

    @GetMapping("/app/creditos")
    public String mostrarCreditos() {
        return "creditos";
    }

    @SuppressWarnings("java:S3516")
    // La vista es fija por diseño MVC; el resultado variable se entrega en Model.
    @GetMapping("/app/creditos/buscar")
    public String buscarCredito(
            @RequestParam(required = false)
            Long idCredito,
            @RequestParam(required = false)
            String numeroCredito,
            @RequestParam(required = false)
            String estado,
            Model model) {

        try {
            if (idCredito != null) {
                CreditoResponse response =
                        creditoService.obtenerCreditoPorId(
                                idCredito
                        );

                model.addAttribute(
                        "creditoResultado",
                        response
                );
            } else if (numeroCredito != null
                    && !numeroCredito.isBlank()) {

                CreditoResponse response =
                        creditoService
                                .buscarPorNumeroCredito(
                                        numeroCredito.trim()
                                );

                model.addAttribute(
                        "creditoResultado",
                        response
                );
            } else if (estado != null
                    && !estado.isBlank()) {

                List<CreditoResponse> responses =
                        creditoService.listarPorEstado(
                                estado.trim()
                        );

                model.addAttribute(
                        "creditosResultado",
                        responses
                );
            } else {
                model.addAttribute(
                        "error",
                        "Selecciona un criterio de búsqueda."
                );
            }
        } catch (RuntimeException exception) {
            model.addAttribute(
                    "error",
                    exception.getMessage()
            );
        }

        return "creditos";
    }
}
