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
import pe.edu.utp.microcreditos.record.ClienteRequest;
import pe.edu.utp.microcreditos.record.ClienteResponse;
import pe.edu.utp.microcreditos.service.ClienteService;

@Controller
@RequiredArgsConstructor
public class ClienteWebController {

    private static final String VIEW_CLIENTES = "clientes";
    private static final String MODEL_CLIENTE_REQUEST =
            "clienteRequest";
    private static final String MODEL_CLIENTE_RESULTADO =
            "clienteResultado";
    private static final String MODEL_MENSAJE = "mensaje";
    private static final String MODEL_ERROR = "error";

    private final ClienteService clienteService;

    @GetMapping("/app/clientes")
    public String mostrarClientes(Model model) {
        prepararFormulario(model);
        return VIEW_CLIENTES;
    }

    @SuppressWarnings("java:S3516")
    // La vista es fija por diseño MVC; el resultado variable se entrega en Model.
    @PostMapping("/app/clientes/registrar")
    public String registrarCliente(
            @Valid
            @ModelAttribute(MODEL_CLIENTE_REQUEST)
            ClienteRequest request,
            BindingResult bindingResult,
            Model model) {

        if (bindingResult.hasErrors()) {
            return VIEW_CLIENTES;
        }

        try {
            ClienteResponse response =
                    clienteService.registrarCliente(request);

            model.addAttribute(
                    MODEL_CLIENTE_RESULTADO,
                    response
            );
            model.addAttribute(
                    MODEL_MENSAJE,
                    "Cliente registrado correctamente."
            );
            model.addAttribute(
                    MODEL_CLIENTE_REQUEST,
                    new ClienteRequest()
            );
        } catch (RuntimeException exception) {
            model.addAttribute(
                    MODEL_ERROR,
                    exception.getMessage()
            );
        }

        return VIEW_CLIENTES;
    }

    @SuppressWarnings("java:S3516")
    // La vista es fija por diseño MVC; el resultado variable se entrega en Model.
    @GetMapping("/app/clientes/buscar")
    public String buscarCliente(
            @RequestParam(required = false)
            Long idCliente,
            @RequestParam(required = false)
            String codigoCliente,
            Model model) {

        prepararFormulario(model);

        try {
            ClienteResponse response;

            if (idCliente != null) {
                response =
                        clienteService.obtenerClientePorId(
                                idCliente
                        );
            } else if (codigoCliente != null
                    && !codigoCliente.isBlank()) {

                response =
                        clienteService.buscarPorCodigo(
                                codigoCliente.trim()
                        );
            } else {
                model.addAttribute(
                        MODEL_ERROR,
                        "Ingresa un ID o código de cliente."
                );
                return VIEW_CLIENTES;
            }

            model.addAttribute(
                    MODEL_CLIENTE_RESULTADO,
                    response
            );
        } catch (RuntimeException exception) {
            model.addAttribute(
                    MODEL_ERROR,
                    exception.getMessage()
            );
        }

        return VIEW_CLIENTES;
    }

    private void prepararFormulario(Model model) {
        if (!model.containsAttribute(
                MODEL_CLIENTE_REQUEST
        )) {
            model.addAttribute(
                    MODEL_CLIENTE_REQUEST,
                    new ClienteRequest()
            );
        }
    }
}
