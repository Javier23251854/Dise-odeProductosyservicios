package pe.edu.utp.microcreditos.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import pe.edu.utp.microcreditos.patron.facade.ProcesoAprobacionFacade;
import pe.edu.utp.microcreditos.record.ProcesoAprobacionResponse;
import pe.edu.utp.microcreditos.record.SolicitudCreditoRequest;

@Controller
@RequiredArgsConstructor
public class ProcesoAprobacionWebController {

    private static final String VIEW_PROCESOS = "procesos";
    private static final String MODEL_SOLICITUD_REQUEST =
            "solicitudRequest";
    private static final String MODEL_PROCESO_RESULTADO =
            "procesoResultado";
    private static final String MODEL_MENSAJE = "mensaje";
    private static final String MODEL_ERROR = "error";

    private final ProcesoAprobacionFacade procesoAprobacionFacade;

    @GetMapping("/app/procesos")
    public String mostrarProceso(Model model) {
        prepararFormulario(model);
        return VIEW_PROCESOS;
    }

    @SuppressWarnings("java:S3516")
    // La vista es fija por diseño MVC; el resultado variable se entrega en Model.
    @PostMapping("/app/procesos/credito-completo")
    public String procesarCreditoCompleto(
            @Valid
            @ModelAttribute(MODEL_SOLICITUD_REQUEST)
            SolicitudCreditoRequest request,
            BindingResult bindingResult,
            Model model) {

        if (bindingResult.hasErrors()) {
            return VIEW_PROCESOS;
        }

        try {
            ProcesoAprobacionResponse response =
                    procesoAprobacionFacade
                            .procesarCreditoCompleto(
                                    request
                            );

            model.addAttribute(
                    MODEL_PROCESO_RESULTADO,
                    response
            );
            model.addAttribute(
                    MODEL_MENSAJE,
                    response.getMensaje()
            );
        } catch (RuntimeException exception) {
            model.addAttribute(
                    MODEL_ERROR,
                    exception.getMessage()
            );
        }

        return VIEW_PROCESOS;
    }

    private void prepararFormulario(Model model) {
        if (!model.containsAttribute(
                MODEL_SOLICITUD_REQUEST
        )) {
            model.addAttribute(
                    MODEL_SOLICITUD_REQUEST,
                    new SolicitudCreditoRequest()
            );
        }
    }
}
