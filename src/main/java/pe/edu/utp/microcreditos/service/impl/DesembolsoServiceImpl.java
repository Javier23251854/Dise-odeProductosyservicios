package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.ContratoCredito;
import pe.edu.utp.microcreditos.model.Credito;
import pe.edu.utp.microcreditos.model.CuentaBancaria;
import pe.edu.utp.microcreditos.model.Desembolso;
import pe.edu.utp.microcreditos.model.enums.EstadoCredito;
import pe.edu.utp.microcreditos.record.DesembolsoRequest;
import pe.edu.utp.microcreditos.record.DesembolsoResponse;
import pe.edu.utp.microcreditos.repository.ContratoCreditoRepository;
import pe.edu.utp.microcreditos.repository.CreditoRepository;
import pe.edu.utp.microcreditos.repository.CuentaBancariaRepository;
import pe.edu.utp.microcreditos.repository.DesembolsoRepository;
import pe.edu.utp.microcreditos.service.DesembolsoService;
import pe.edu.utp.microcreditos.util.DecimalUtils;

@Service
@RequiredArgsConstructor
public class DesembolsoServiceImpl
        implements DesembolsoService {

    private static final String CREDITO = "Credito";
    private static final String CUENTA_BANCARIA =
            "CuentaBancaria";

    private final DesembolsoRepository desembolsoRepository;
    private final CreditoRepository creditoRepository;
    private final CuentaBancariaRepository
            cuentaBancariaRepository;
    private final ContratoCreditoRepository
            contratoCreditoRepository;

    @Override
    @Transactional
    public DesembolsoResponse registrarDesembolso(
            Long idCredito,
            DesembolsoRequest request) {

        if (request == null) {
            throw new ReglaNegocioException(
                    "Los datos del desembolso son obligatorios"
            );
        }

        Credito credito = creditoRepository.findById(idCredito)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                CREDITO,
                                idCredito
                        )
                );

        CuentaBancaria cuenta =
                cuentaBancariaRepository.findById(
                                request.getIdCuenta()
                        )
                        .orElseThrow(() ->
                                new RecursoNoEncontradoException(
                                        CUENTA_BANCARIA,
                                        request.getIdCuenta()
                                )
                        );

        if (desembolsoRepository
                .findByCredito(credito)
                .isPresent()) {

            throw new ReglaNegocioException(
                    "El crédito ya fue desembolsado"
            );
        }

        if (!EstadoCredito.APROBADO.equals(
                credito.getEstadoCredito()
        )) {
            throw new ReglaNegocioException(
                    "Solo se puede desembolsar un "
                            + "crédito en estado APROBADO"
            );
        }

        Cliente clienteDelCredito =
                obtenerClienteDelCredito(credito);

        Cliente clienteDeLaCuenta =
                cuenta.getCliente();

        if (!cuenta.validarCuenta()) {
            throw new ReglaNegocioException(
                    "La cuenta bancaria no es válida"
            );
        }

        if (clienteDeLaCuenta == null
                || clienteDeLaCuenta.getIdCliente() == null
                || !clienteDelCredito.getIdCliente().equals(
                clienteDeLaCuenta.getIdCliente()
        )) {

            throw new ReglaNegocioException(
                    "La cuenta bancaria no pertenece "
                            + "al cliente del crédito"
            );
        }

        desembolsoRepository
                .findByNumeroOperacion(
                        request.getNumeroOperacion()
                )
                .ifPresent(desembolso -> {
                    throw new ReglaNegocioException(
                            "El número de operación ya existe"
                    );
                });

        if (!cuenta.permiteDesembolsoPor(
                request.getMedioDesembolso()
        )) {
            throw new ReglaNegocioException(
                    "El tipo de cuenta "
                            + cuenta.getTipoCuenta().name()
                            + " no permite el medio "
                            + "de desembolso "
                            + request.getMedioDesembolso()
            );
        }

        /*
         * Un crédito solo puede desembolsarse después de haber sido
         * formalizado mediante un contrato vigente.
         */
        ContratoCredito contrato =
                contratoCreditoRepository
                        .findByCredito(credito)
                        .orElseThrow(() ->
                                new ReglaNegocioException(
                                        "Debe generar el contrato "
                                                + "del crédito antes "
                                                + "del desembolso"
                                )
                        );

        if (!contrato.estaVigente()) {
            throw new ReglaNegocioException(
                    "El contrato del crédito no está vigente"
            );
        }

        Desembolso desembolso = new Desembolso();
        desembolso.setCredito(credito);
        desembolso.setCuentaBancaria(cuenta);
        desembolso.setMontoDesembolsado(
                credito.getMontoAprobado()
        );
        desembolso.setMedioDesembolso(
                request.getMedioDesembolso()
        );
        desembolso.setNumeroOperacion(
                request.getNumeroOperacion()
        );

        /*
         * Este método de dominio valida el desembolso, lo confirma
         * y cambia el crédito a DESEMBOLSADO.
         */
        desembolso.registrar();

        if (!credito.estaDesembolsado()) {
            throw new ReglaNegocioException(
                    "El crédito no pudo cambiar a DESEMBOLSADO"
            );
        }

        Desembolso guardado =
                desembolsoRepository.save(desembolso);

        if (!guardado.estaConfirmado()) {
            throw new ReglaNegocioException(
                    "El desembolso no pudo ser confirmado"
            );
        }

        /*
         * Se persiste explícitamente el cambio de estado aplicado
         * por Desembolso.registrar().
         */
        creditoRepository.save(credito);

        return mapToResponse(guardado);
    }

    @Override
    @Transactional(readOnly = true)
    public DesembolsoResponse obtenerPorCredito(
            Long idCredito) {

        Credito credito = creditoRepository.findById(idCredito)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                CREDITO,
                                idCredito
                        )
                );

        Desembolso desembolso =
                desembolsoRepository.findByCredito(credito)
                        .orElseThrow(() ->
                                new RecursoNoEncontradoException(
                                        "Desembolso",
                                        "idCredito",
                                        String.valueOf(idCredito)
                                )
                        );

        return mapToResponse(desembolso);
    }

    private Cliente obtenerClienteDelCredito(
            Credito credito) {

        if (credito.getSolicitudCredito() == null
                || credito.getSolicitudCredito()
                .getCliente() == null
                || credito.getSolicitudCredito()
                .getCliente()
                .getIdCliente() == null) {

            throw new ReglaNegocioException(
                    "El crédito no tiene un cliente válido asociado"
            );
        }

        return credito.getSolicitudCredito()
                .getCliente();
    }

    private DesembolsoResponse mapToResponse(
            Desembolso desembolso) {

        DesembolsoResponse response =
                new DesembolsoResponse();

        response.setIdDesembolso(
                desembolso.getIdDesembolso()
        );
        response.setFechaDesembolso(
                desembolso.getFechaDesembolso()
        );
        response.setMontoDesembolsado(
                DecimalUtils.toDouble(
                        desembolso.getMontoDesembolsado()
                )
        );
        response.setMedioDesembolso(
                desembolso.getMedioDesembolso()
        );
        response.setNumeroOperacion(
                desembolso.getNumeroOperacion()
        );
        response.setEstadoDesembolso(
                desembolso.getEstadoDesembolso()
        );
        response.setIdCredito(
                desembolso.getCredito().getIdCredito()
        );
        response.setNumeroCredito(
                desembolso.getCredito()
                        .getNumeroCredito()
        );
        response.setIdCuenta(
                desembolso.getCuentaBancaria()
                        .getIdCuenta()
        );
        response.setNumeroCuenta(
                desembolso.getCuentaBancaria()
                        .getNumeroCuenta()
        );
        response.setTipoCuenta(
                desembolso.getCuentaBancaria()
                        .getTipoCuenta()
                        .name()
        );

        return response;
    }
}
