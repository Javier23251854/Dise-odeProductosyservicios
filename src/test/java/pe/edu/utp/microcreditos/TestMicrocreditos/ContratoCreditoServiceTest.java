package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.ContratoCredito;
import pe.edu.utp.microcreditos.model.Credito;
import pe.edu.utp.microcreditos.model.enums.EstadoCredito;
import pe.edu.utp.microcreditos.record.ContratoCreditoRequest;
import pe.edu.utp.microcreditos.record.ContratoCreditoResponse;
import pe.edu.utp.microcreditos.repository.ContratoCreditoRepository;
import pe.edu.utp.microcreditos.repository.CreditoRepository;
import pe.edu.utp.microcreditos.service.impl.ContratoCreditoServiceImpl;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ContratoCreditoServiceTest {

    @Mock
    private ContratoCreditoRepository contratoCreditoRepository;

    @Mock
    private CreditoRepository creditoRepository;

    @InjectMocks
    private ContratoCreditoServiceImpl contratoCreditoService;

    private Credito credito;
    private ContratoCredito contrato;
    private ContratoCreditoRequest request;

    @BeforeEach
    void setUp() {
        System.out.println("=== CONFIGURACIÓN DE CONTRATO CRÉDITO SERVICE TEST ===");

        credito = new Credito();
        credito.setIdCredito(1L);
        credito.setNumeroCredito("CRE-00001");
        credito.setEstadoCredito(EstadoCredito.APROBADO);

        contrato = new ContratoCredito();
        contrato.setIdContrato(1L);
        contrato.setCredito(credito);
        contrato.setNumeroContrato("CON-00001");
        contrato.setFechaContrato(LocalDate.now());
        contrato.setFechaInicio(LocalDate.now());
        contrato.setFechaFin(LocalDate.now().plusMonths(12));
        contrato.setCondiciones("Condiciones estándar");

        request = new ContratoCreditoRequest();
        request.setFechaInicio(LocalDate.now());
        request.setFechaFin(LocalDate.now().plusMonths(12));
        request.setCondiciones("Condiciones estándar");

        System.out.println(" Configuración completada");
        System.out.println();
    }

    @Test
    void generarContrato_exito() {
        System.out.println("=== TEST: GENERAR CONTRATO EXITOSO ===");

        when(creditoRepository.findById(1L)).thenReturn(Optional.of(credito));
        when(contratoCreditoRepository.findByCredito(credito)).thenReturn(Optional.empty());
        when(contratoCreditoRepository.save(any(ContratoCredito.class)))
                .thenAnswer(invocation -> {
                    ContratoCredito c = invocation.getArgument(0);
                    c.setIdContrato(1L);
                    return c;
                });

        ContratoCreditoResponse response = contratoCreditoService.generarContrato(1L, request);

        assertNotNull(response);
        assertEquals(1L, response.getIdContrato());
        assertNotNull(response.getNumeroContrato());
        assertEquals("Condiciones estándar", response.getCondiciones());
        assertTrue(response.isVigente());

        System.out.println(" Contrato generado exitosamente");
        System.out.println("   - ID: " + response.getIdContrato());

        verify(contratoCreditoRepository).save(any(ContratoCredito.class));
    }

    @Test
    void generarContrato_creditoNoAprobado() {
        System.out.println("=== TEST: CRÉDITO NO APROBADO ===");

        credito.setEstadoCredito(EstadoCredito.DESEMBOLSADO);
        when(creditoRepository.findById(1L)).thenReturn(Optional.of(credito));

        assertThrows(ReglaNegocioException.class, () -> contratoCreditoService.generarContrato(1L, request));
        System.out.println(" Excepción lanzada correctamente (crédito no aprobado)");
        verify(contratoCreditoRepository, never()).save(any(ContratoCredito.class));
    }

    @Test
    void generarContrato_yaExisteContrato() {
        System.out.println("=== TEST: YA EXISTE CONTRATO ===");

        when(creditoRepository.findById(1L)).thenReturn(Optional.of(credito));
        when(contratoCreditoRepository.findByCredito(credito)).thenReturn(Optional.of(contrato));

        assertThrows(ReglaNegocioException.class, () -> contratoCreditoService.generarContrato(1L, request));
        System.out.println(" Excepción lanzada correctamente (contrato ya existe)");
        verify(contratoCreditoRepository, never()).save(any(ContratoCredito.class));
    }

    @Test
    void obtenerContratoPorCredito_exito() {
        System.out.println("=== TEST: OBTENER CONTRATO POR CRÉDITO EXITOSO ===");

        when(creditoRepository.findById(1L)).thenReturn(Optional.of(credito));
        when(contratoCreditoRepository.findByCredito(credito)).thenReturn(Optional.of(contrato));

        ContratoCreditoResponse response = contratoCreditoService.obtenerContratoPorCredito(1L);

        assertNotNull(response);
        assertEquals(1L, response.getIdContrato());
        assertEquals("CON-00001", response.getNumeroContrato());

        System.out.println(" Contrato obtenido exitosamente");
    }

    @Test
    void obtenerContratoPorCredito_noEncontrado() {
        System.out.println("=== TEST: CONTRATO NO ENCONTRADO ===");

        when(creditoRepository.findById(1L)).thenReturn(Optional.of(credito));
        when(contratoCreditoRepository.findByCredito(credito)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> contratoCreditoService.obtenerContratoPorCredito(1L));
        System.out.println(" Excepción lanzada correctamente (contrato no encontrado)");
    }
}