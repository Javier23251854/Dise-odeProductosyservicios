package pe.edu.utp.microcreditos.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import pe.edu.utp.microcreditos.record.PagoRequest;
import pe.edu.utp.microcreditos.record.PagoResponse;
import pe.edu.utp.microcreditos.service.PagoService;

import java.time.LocalDate;
import java.util.List;

@Controller
@RequiredArgsConstructor
public class PagoWebController {

    private static final String VIEW_PAGOS = "pagos";
    private static final String MODEL_PAGO_REQUEST =
            "pagoRequest";
    private static final String MODEL_PAGO_RESULTADO =
            "pagoResultado";
    private static final String MODEL_PAGOS_RESULTADO =
            "pagosResultado";
    private static final String MODEL_MENSAJE = "mensaje";
    private static final String MODEL_ERROR = "error";

    private final PagoService pagoService;

    @GetMapping("/app/pagos")
    public String mostrarPagos(Model model) {
        prepararFormulario(model);
        return VIEW_PAGOS;
    }

    @SuppressWarnings("java:S3516")
    // La vista es fija por diseño MVC; el resultado variable se entrega en Model.
    @PostMapping("/app/pagos/registrar")
    public String registrarPago(
            @Valid
            @ModelAttribute(MODEL_PAGO_REQUEST)
            PagoRequest request,
            BindingResult bindingResult,
            Model model) {

        if (bindingResult.hasErrors()) {
            return VIEW_PAGOS;
        }

        try {
            PagoResponse response =
                    pagoService.registrarPago(request);

            model.addAttribute(
                    MODEL_PAGO_RESULTADO,
                    response
            );
            model.addAttribute(
                    MODEL_MENSAJE,
                    "Pago registrado y distribuido "
                            + "correctamente."
            );
            model.addAttribute(
                    MODEL_PAGO_REQUEST,
                    new PagoRequest()
            );
        } catch (RuntimeException exception) {
            model.addAttribute(
                    MODEL_ERROR,
                    exception.getMessage()
            );
        }

        return VIEW_PAGOS;
    }

    @SuppressWarnings("java:S3516")
    // La vista es fija por diseño MVC; el resultado variable se entrega en Model.
    @GetMapping("/app/pagos/cuota")
    public String listarPorCuota(
            @RequestParam Long idCuota,
            Model model) {

        prepararFormulario(model);

        try {
            List<PagoResponse> responses =
                    pagoService.listarPagosPorCuota(
                            idCuota
                    );

            model.addAttribute(
                    MODEL_PAGOS_RESULTADO,
                    responses
            );
        } catch (RuntimeException exception) {
            model.addAttribute(
                    MODEL_ERROR,
                    exception.getMessage()
            );
        }

        return VIEW_PAGOS;
    }

    @SuppressWarnings("java:S3516")
    // La vista es fija por diseño MVC; el resultado variable se entrega en Model.
    @GetMapping("/app/pagos/fechas")
    public String listarPorFechas(
            @RequestParam LocalDate fechaInicio,
            @RequestParam LocalDate fechaFin,
            Model model) {

        prepararFormulario(model);

        try {
            List<PagoResponse> responses =
                    pagoService.listarPagosPorRangoFechas(
                            fechaInicio,
                            fechaFin
                    );

            model.addAttribute(
                    MODEL_PAGOS_RESULTADO,
                    responses
            );
        } catch (RuntimeException exception) {
            model.addAttribute(
                    MODEL_ERROR,
                    exception.getMessage()
            );
        }

        return VIEW_PAGOS;
    }

    private void prepararFormulario(Model model) {
        if (!model.containsAttribute(
                MODEL_PAGO_REQUEST
        )) {
            model.addAttribute(
                    MODEL_PAGO_REQUEST,
                    new PagoRequest()
            );
        }
    }
}
