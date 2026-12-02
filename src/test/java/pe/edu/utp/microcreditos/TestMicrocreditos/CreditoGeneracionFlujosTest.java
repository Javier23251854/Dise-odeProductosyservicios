package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.EvaluacionCredito;
import pe.edu.utp.microcreditos.model.ResultadoEvaluacion;
import pe.edu.utp.microcreditos.model.SolicitudCredito;
import pe.edu.utp.microcreditos.model.enums.DecisionEvaluacion;
import pe.edu.utp.microcreditos.model.enums.EstadoSolicitud;
import pe.edu.utp.microcreditos.repository.CreditoRepository;
import pe.edu.utp.microcreditos.repository.CuentaBancariaRepository;
import pe.edu.utp.microcreditos.repository.DesembolsoRepository;
import pe.edu.utp.microcreditos.repository.EvaluacionCreditoRepository;
import pe.edu.utp.microcreditos.repository.ResultadoEvaluacionRepository;
import pe.edu.utp.microcreditos.repository.SolicitudCreditoRepository;
import pe.edu.utp.microcreditos.service.DesembolsoService;
import pe.edu.utp.microcreditos.service.NumeroCreditoService;
import pe.edu.utp.microcreditos.service.impl.CreditoServiceImpl;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreditoGeneracionFlujosTest {

    @Mock
    private CreditoRepository creditoRepository;

    @Mock
    private SolicitudCreditoRepository
            solicitudCreditoRepository;

    @Mock
    private EvaluacionCreditoRepository
            evaluacionCreditoRepository;

    @Mock
    private ResultadoEvaluacionRepository
            resultadoEvaluacionRepository;

    @Mock
    private CuentaBancariaRepository
            cuentaBancariaRepository;

    @Mock
    private DesembolsoRepository desembolsoRepository;

    @Mock
    private DesembolsoService desembolsoService;

    @Mock
    private NumeroCreditoService numeroCreditoService;

    @InjectMocks
    private CreditoServiceImpl creditoService;

    private SolicitudCredito solicitud;
    private EvaluacionCredito evaluacion;
    private ResultadoEvaluacion resultado;

    @BeforeEach
    void setUp() {
        solicitud = new SolicitudCredito();
        solicitud.setIdSolicitud(1L);
        solicitud.setEstadoSolicitud(
                EstadoSolicitud.APROBADA
        );

        evaluacion = new EvaluacionCredito();
        evaluacion.setIdEvaluacion(2L);
        evaluacion.setSolicitudCredito(solicitud);

        resultado = new ResultadoEvaluacion();
        resultado.setEvaluacionCredito(evaluacion);
        resultado.setDecision(
                DecisionEvaluacion.APROBADO
        );
        resultado.setMontoAprobado(5000.0);
        resultado.setTasaInteresAprobada(12.0);
        resultado.setPlazoAprobadoMeses(12);
    }

    @Test
    void generarCredito_rechazaSolicitudPendiente() {
        solicitud.setEstadoSolicitud(
                EstadoSolicitud.PENDIENTE
        );

        when(solicitudCreditoRepository.findById(1L))
                .thenReturn(Optional.of(solicitud));

        when(creditoRepository
                .findBySolicitudCredito(solicitud))
                .thenReturn(Optional.empty());

        assertThrows(
                ReglaNegocioException.class,
                () -> creditoService.generarCredito(1L)
        );

        verifyNoInteractions(
                evaluacionCreditoRepository,
                resultadoEvaluacionRepository,
                numeroCreditoService
        );
    }

    @Test
    void generarCredito_rechazaResultadoNoAprobado() {
        resultado.setDecision(
                DecisionEvaluacion.RECHAZADO
        );

        prepararHastaEvaluacion();

        when(resultadoEvaluacionRepository
                .findByEvaluacionCredito(evaluacion))
                .thenReturn(Optional.of(resultado));

        assertThrows(
                ReglaNegocioException.class,
                () -> creditoService.generarCredito(1L)
        );

        verifyNoInteractions(numeroCreditoService);
    }

    @Test
    void generarCredito_rechazaSiNoExisteEvaluacion() {
        when(solicitudCreditoRepository.findById(1L))
                .thenReturn(Optional.of(solicitud));

        when(creditoRepository
                .findBySolicitudCredito(solicitud))
                .thenReturn(Optional.empty());

        when(evaluacionCreditoRepository
                .findBySolicitudCredito(solicitud))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> creditoService.generarCredito(1L)
        );

        verifyNoInteractions(
                resultadoEvaluacionRepository,
                numeroCreditoService
        );
    }

    @Test
    void generarCredito_rechazaSiNoExisteResultado() {
        prepararHastaEvaluacion();

        when(resultadoEvaluacionRepository
                .findByEvaluacionCredito(evaluacion))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> creditoService.generarCredito(1L)
        );

        verify(numeroCreditoService, never())
                .generarSiguienteNumero();
    }

    private void prepararHastaEvaluacion() {
        when(solicitudCreditoRepository.findById(1L))
                .thenReturn(Optional.of(solicitud));

        when(creditoRepository
                .findBySolicitudCredito(solicitud))
                .thenReturn(Optional.empty());

        when(evaluacionCreditoRepository
                .findBySolicitudCredito(solicitud))
                .thenReturn(Optional.of(evaluacion));
    }
}
