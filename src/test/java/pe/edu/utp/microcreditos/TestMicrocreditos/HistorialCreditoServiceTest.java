package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.utp.microcreditos.config.TimeConfig;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.HistorialCredito;
import pe.edu.utp.microcreditos.model.enums.CalificacionHistorial;
import pe.edu.utp.microcreditos.record.HistorialCreditoRequest;
import pe.edu.utp.microcreditos.record.HistorialCreditoResponse;
import pe.edu.utp.microcreditos.repository.ClienteRepository;
import pe.edu.utp.microcreditos.repository.HistorialCreditoRepository;
import pe.edu.utp.microcreditos.service.impl.HistorialCreditoServiceImpl;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HistorialCreditoServiceTest {

    @Mock
    private HistorialCreditoRepository
            historialCreditoRepository;

    @Mock
    private ClienteRepository clienteRepository;

    @InjectMocks
    private HistorialCreditoServiceImpl service;

    private Cliente cliente;
    private HistorialCreditoRequest request;

    @BeforeEach
    void setUp() {
        cliente = new Cliente();
        cliente.setIdCliente(1L);
        cliente.setCodigoCliente("CLI-001");
        cliente.setNombres("Ana");
        cliente.setApellidos("Torres");

        request = new HistorialCreditoRequest();
        request.setIdCliente(1L);
        request.setEntidadConsultada(
                "Central de Riesgos"
        );
        request.setCalificacion(
                CalificacionHistorial.NORMAL
        );
        request.setDeudaVigente(500.0);
        request.setDeudaAtrasada(0.0);
    }

    @Test
    void registrarConsulta_exito() {
        when(clienteRepository.findById(1L))
                .thenReturn(Optional.of(cliente));

        when(historialCreditoRepository
                .existsByClienteAndEntidadConsultadaIgnoreCaseAndFechaConsulta(
                        cliente,
                        "Central de Riesgos",
                        LocalDate.now(
                                TimeConfig.ZONA_NEGOCIO
                        )
                ))
                .thenReturn(false);

        when(historialCreditoRepository.save(
                any(HistorialCredito.class)
        )).thenAnswer(invocation -> {
            HistorialCredito historial =
                    invocation.getArgument(0);

            historial.setIdHistorial(10L);
            return historial;
        });

        HistorialCreditoResponse response =
                service.registrarConsulta(request);

        assertEquals(10L, response.getIdHistorial());
        assertEquals(500.0, response.getDeudaTotal());
        assertTrue(response.isConsultaReciente());
        assertTrue(response.isAptoParaEvaluacion());
        assertFalse(response.isTieneAtraso());
        assertFalse(response.isRiesgoAlto());

        verify(historialCreditoRepository)
                .save(any(HistorialCredito.class));
    }

    @Test
    void registrarConsulta_detectaAtrasoYRiesgo() {
        request.setCalificacion(
                CalificacionHistorial.DUDOSO
        );
        request.setDeudaAtrasada(150.0);

        when(clienteRepository.findById(1L))
                .thenReturn(Optional.of(cliente));

        when(historialCreditoRepository
                .existsByClienteAndEntidadConsultadaIgnoreCaseAndFechaConsulta(
                        any(Cliente.class),
                        any(String.class),
                        any(LocalDate.class)
                ))
                .thenReturn(false);

        when(historialCreditoRepository.save(
                any(HistorialCredito.class)
        )).thenAnswer(invocation ->
                invocation.getArgument(0)
        );

        HistorialCreditoResponse response =
                service.registrarConsulta(request);

        assertEquals(650.0, response.getDeudaTotal());
        assertTrue(response.isTieneAtraso());
        assertTrue(response.isRiesgoAlto());
        assertFalse(response.isAptoParaEvaluacion());
    }

    @Test
    void registrarConsulta_rechazaDuplicadaDelDia() {
        when(clienteRepository.findById(1L))
                .thenReturn(Optional.of(cliente));

        when(historialCreditoRepository
                .existsByClienteAndEntidadConsultadaIgnoreCaseAndFechaConsulta(
                        any(Cliente.class),
                        any(String.class),
                        any(LocalDate.class)
                ))
                .thenReturn(true);

        assertThrows(
                ReglaNegocioException.class,
                () -> service.registrarConsulta(request)
        );

        verify(historialCreditoRepository, never())
                .save(any(HistorialCredito.class));
    }

    @Test
    void registrarConsulta_requestNulo() {
        assertThrows(
                ReglaNegocioException.class,
                () -> service.registrarConsulta(null)
        );
    }

    @Test
    void registrarConsulta_clienteNoExiste() {
        when(clienteRepository.findById(1L))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> service.registrarConsulta(request)
        );
    }

    @Test
    void registrarConsulta_rechazaDeudaNegativa() {
        request.setDeudaAtrasada(-1.0);

        assertThrows(
                ReglaNegocioException.class,
                () -> service.registrarConsulta(request)
        );

        verify(clienteRepository, never())
                .findById(any());
    }

    @Test
    void obtenerUltimoPorCliente_exito() {
        HistorialCredito historial =
                crearHistorial(
                        20L,
                        CalificacionHistorial.NORMAL,
                        "100.00",
                        "0.00"
                );

        when(clienteRepository.findById(1L))
                .thenReturn(Optional.of(cliente));

        when(historialCreditoRepository
                .findTopByClienteOrderByFechaConsultaDesc(
                        cliente
                ))
                .thenReturn(Optional.of(historial));

        HistorialCreditoResponse response =
                service.obtenerUltimoPorCliente(1L);

        assertEquals(20L, response.getIdHistorial());
        assertEquals(
                "Central de Riesgos",
                response.getEntidadConsultada()
        );
    }

    @Test
    void obtenerUltimoPorCliente_sinHistorial() {
        when(clienteRepository.findById(1L))
                .thenReturn(Optional.of(cliente));

        when(historialCreditoRepository
                .findTopByClienteOrderByFechaConsultaDesc(
                        cliente
                ))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> service.obtenerUltimoPorCliente(1L)
        );
    }

    @Test
    void listarPorCliente_ordenDevueltoPorRepositorio() {
        HistorialCredito primero =
                crearHistorial(
                        1L,
                        CalificacionHistorial.NORMAL,
                        "100.00",
                        "0.00"
                );

        HistorialCredito segundo =
                crearHistorial(
                        2L,
                        CalificacionHistorial.CPP,
                        "200.00",
                        "10.00"
                );

        when(clienteRepository.findById(1L))
                .thenReturn(Optional.of(cliente));

        when(historialCreditoRepository
                .findByClienteOrderByFechaConsultaDesc(
                        cliente
                ))
                .thenReturn(
                        List.of(segundo, primero)
                );

        List<HistorialCreditoResponse> responses =
                service.listarPorCliente(1L);

        assertEquals(2, responses.size());
        assertEquals(
                2L,
                responses.getFirst()
                        .getIdHistorial()
        );
    }

    private HistorialCredito crearHistorial(
            Long id,
            CalificacionHistorial calificacion,
            String vigente,
            String atrasada) {

        HistorialCredito historial =
                new HistorialCredito();

        historial.setIdHistorial(id);
        historial.setCliente(cliente);
        historial.setEntidadConsultada(
                "Central de Riesgos"
        );
        historial.setCalificacion(calificacion);
        historial.setDeudaVigente(
                new BigDecimal(vigente)
        );
        historial.setDeudaAtrasada(
                new BigDecimal(atrasada)
        );
        historial.setFechaConsulta(
                LocalDate.now(
                        TimeConfig.ZONA_NEGOCIO
                )
        );

        return historial;
    }
}
