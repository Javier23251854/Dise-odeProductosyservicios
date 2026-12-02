package pe.edu.utp.microcreditos.graphql;

import lombok.RequiredArgsConstructor;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import pe.edu.utp.microcreditos.record.ClienteResponse;
import pe.edu.utp.microcreditos.record.CreditoResponse;
import pe.edu.utp.microcreditos.service.ClienteService;
import pe.edu.utp.microcreditos.service.CreditoService;

import java.util.List;

@Controller
@RequiredArgsConstructor
public class MicrocreditoQueryController {

    private final ClienteService clienteService;
    private final CreditoService creditoService;

    @QueryMapping
    @PreAuthorize(
            "hasAnyRole('ADMIN', 'ANALISTA')"
    )
    public ClienteResponse cliente(
            @Argument Long id) {

        return clienteService
                .obtenerClientePorId(id);
    }

    @QueryMapping
    @PreAuthorize(
            "hasAnyRole('ADMIN', 'ANALISTA')"
    )
    public ClienteResponse clientePorCodigo(
            @Argument String codigoCliente) {

        return clienteService
                .buscarPorCodigo(codigoCliente);
    }

    @QueryMapping
    @PreAuthorize(
            "hasAnyRole("
                    + "'ADMIN', "
                    + "'ANALISTA', "
                    + "'CAJA', "
                    + "'COBRANZA'"
                    + ")"
    )
    public CreditoResponse credito(
            @Argument Long id) {

        return creditoService
                .obtenerCreditoPorId(id);
    }

    @QueryMapping
    @PreAuthorize(
            "hasAnyRole("
                    + "'ADMIN', "
                    + "'ANALISTA', "
                    + "'CAJA', "
                    + "'COBRANZA'"
                    + ")"
    )
    public CreditoResponse creditoPorNumero(
            @Argument String numeroCredito) {

        return creditoService
                .buscarPorNumeroCredito(
                        numeroCredito
                );
    }

    @QueryMapping
    @PreAuthorize(
            "hasAnyRole("
                    + "'ADMIN', "
                    + "'ANALISTA', "
                    + "'CAJA', "
                    + "'COBRANZA'"
                    + ")"
    )
    public List<CreditoResponse>
    creditosPorEstado(
            @Argument String estado) {

        return creditoService
                .listarPorEstado(estado);
    }
}