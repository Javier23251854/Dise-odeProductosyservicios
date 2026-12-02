package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.*;
import pe.edu.utp.microcreditos.model.enums.EstadoCredito;
import pe.edu.utp.microcreditos.record.CreditoResponse;
import pe.edu.utp.microcreditos.record.DesembolsoRequest;
import pe.edu.utp.microcreditos.repository.*;
import pe.edu.utp.microcreditos.service.CreditoService;
import pe.edu.utp.microcreditos.service.DesembolsoService;
import pe.edu.utp.microcreditos.service.NumeroCreditoService;
import pe.edu.utp.microcreditos.patron.factory.CreditoFactory;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CreditoServiceImpl implements CreditoService {

    private static final String CREDITO = "Credito";

    private final CreditoRepository creditoRepository;
    private final SolicitudCreditoRepository solicitudCreditoRepository;
    private final EvaluacionCreditoRepository evaluacionCreditoRepository;
    private final ResultadoEvaluacionRepository resultadoEvaluacionRepository;
    private final CuentaBancariaRepository cuentaBancariaRepository;
    private final DesembolsoRepository desembolsoRepository;
    private final DesembolsoService desembolsoService;
    private final NumeroCreditoService numeroCreditoService;

    @Override
    @Transactional
    public CreditoResponse generarCredito(Long idSolicitud) {
        SolicitudCredito solicitud = solicitudCreditoRepository.findById(idSolicitud)
                .orElseThrow(() -> new RecursoNoEncontradoException("SolicitudCredito", idSolicitud));

        if (creditoRepository.findBySolicitudCredito(solicitud).isPresent()) {
            throw new ReglaNegocioException("Ya existe un crédito generado para esta solicitud");
        }

        /*
         * La solicitud debe haber completado el proceso de evaluación.
         * Se utiliza el comportamiento de dominio de SolicitudCredito
         * en lugar de comparar el enum directamente.
         */
        if (!solicitud.estaAprobada()) {
            throw new ReglaNegocioException(
                    "Solo se puede generar crédito para una solicitud aprobada"
            );
        }

        EvaluacionCredito evaluacion = evaluacionCreditoRepository.findBySolicitudCredito(solicitud)
                .orElseThrow(() -> new RecursoNoEncontradoException("EvaluacionCredito", "solicitud", idSolicitud.toString()));

        ResultadoEvaluacion resultado = resultadoEvaluacionRepository.findByEvaluacionCredito(evaluacion)
                .orElseThrow(() -> new RecursoNoEncontradoException("ResultadoEvaluacion", "evaluacion", evaluacion.getIdEvaluacion().toString()));

        if (!resultado.esAprobado()) {
            throw new ReglaNegocioException("No se puede generar crédito porque la evaluación no fue aprobada");
        }

        Credito credito = CreditoFactory.crearDesdeResultado(
                resultado,
                numeroCreditoService.generarSiguienteNumero()
        );
        credito.setSolicitudCredito(solicitud);
        credito.setEstadoCredito(EstadoCredito.APROBADO);
        credito = creditoRepository.save(credito);
        return mapToResponse(credito);
    }

    @Override
    public CreditoResponse obtenerCreditoPorId(Long id) {
        Credito credito = creditoRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(CREDITO, id));
        return mapToResponse(credito);
    }

    @Override
    public CreditoResponse buscarPorNumeroCredito(String numeroCredito) {
        Credito credito = creditoRepository.findByNumeroCredito(numeroCredito)
                .orElseThrow(() -> new RecursoNoEncontradoException(CREDITO, "numeroCredito", numeroCredito));
        return mapToResponse(credito);
    }

    @Override
    public CreditoResponse desembolsarCredito(Long idCredito) {
        Credito credito = creditoRepository.findById(idCredito)
                .orElseThrow(() -> new RecursoNoEncontradoException(CREDITO, idCredito));

        Desembolso desembolsoExistente = desembolsoRepository.findByCredito(credito).orElse(null);
        if (desembolsoExistente != null && desembolsoExistente.estaConfirmado()) {
            return mapToResponse(credito);
        }

        throw new ReglaNegocioException(
                "Para desembolsar el crédito debe enviar idCuenta, medioDesembolso y numeroOperacion. " +
                        "Use el método desembolsarCredito(Long idCredito, DesembolsoRequest request) con los datos requeridos."
        );
    }

    @Override
    public CreditoResponse desembolsarCredito(Long idCredito, DesembolsoRequest request) {
        Credito credito = creditoRepository.findById(idCredito)
                .orElseThrow(() -> new RecursoNoEncontradoException(CREDITO, idCredito));

        if (credito.getSolicitudCredito() == null || credito.getSolicitudCredito().getCliente() == null) {
            throw new ReglaNegocioException("El crédito no tiene cliente asociado. No se puede desembolsar.");
        }

        CuentaBancaria cuenta = cuentaBancariaRepository.findById(request.getIdCuenta())
                .orElseThrow(() -> new RecursoNoEncontradoException("CuentaBancaria", request.getIdCuenta()));

        Cliente clienteCredito = credito.getSolicitudCredito().getCliente();
        Cliente clienteCuenta = cuenta.getCliente();

        if (!clienteCredito.getIdCliente().equals(clienteCuenta.getIdCliente())) {
            throw new ReglaNegocioException("La cuenta bancaria no pertenece al cliente del crédito");
        }

        if (!cuenta.validarCuenta()) {
            throw new ReglaNegocioException("La cuenta bancaria no es válida");
        }

        desembolsoRepository.findByNumeroOperacion(request.getNumeroOperacion())
                .ifPresent(d -> {
                    throw new ReglaNegocioException("El número de operación ya existe");
                });

        if (!cuenta.permiteDesembolsoPor(request.getMedioDesembolso())) {
            throw new ReglaNegocioException(
                    "El tipo de cuenta " + cuenta.getTipoCuenta().name()
                            + " no permite el medio de desembolso " + request.getMedioDesembolso()
            );
        }

        desembolsoService.registrarDesembolso(idCredito, request);

        credito = creditoRepository.findById(idCredito)
                .orElseThrow(() -> new RecursoNoEncontradoException(CREDITO, idCredito));

        return mapToResponse(credito);
    }

    @Override
    public CreditoResponse actualizarEstadoCredito(Long idCredito, String estado) {
        Credito credito = creditoRepository.findById(idCredito)
                .orElseThrow(() -> new RecursoNoEncontradoException(CREDITO, idCredito));

        if (credito.estaCancelado()) {
            throw new ReglaNegocioException("No se puede cambiar el estado de un crédito cancelado");
        }

        throw new ReglaNegocioException(
                "El cambio genérico de estado está deshabilitado. "
                        + "Utilice el proceso de desembolso, pago/cierre o reprogramación correspondiente.");
    }

    @Override
    public List<CreditoResponse> listarPorEstado(String estado) {
        EstadoCredito estadoEnum = EstadoCredito.valueOf(estado.toUpperCase());
        return creditoRepository.findByEstadoCredito(estadoEnum)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    private CreditoResponse mapToResponse(Credito credito) {
        CreditoResponse response = new CreditoResponse();
        response.setIdCredito(credito.getIdCredito());
        response.setNumeroCredito(credito.getNumeroCredito());
        response.setFechaAprobacion(credito.getFechaAprobacion());
        response.setMontoAprobado(DecimalUtils.toDouble(credito.getMontoAprobado()));
        response.setPlazoMeses(credito.getPlazoMeses());
        response.setEstadoCredito(credito.getEstadoCredito().name());
        response.setSaldoCapital(DecimalUtils.toDouble(credito.getSaldoCapital()));
        return response;
    }
}
