package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.utp.microcreditos.exception.EstadoInvalidoException;
import pe.edu.utp.microcreditos.model.Cuota;
import pe.edu.utp.microcreditos.model.enums.EstadoCuota;
import pe.edu.utp.microcreditos.record.CuotaResponse;
import pe.edu.utp.microcreditos.repository.CuotaRepository;
import pe.edu.utp.microcreditos.service.impl.CuotaServiceImpl;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CuotaServiceTest {

    @Mock
    private CuotaRepository cuotaRepository;

    @InjectMocks
    private CuotaServiceImpl cuotaService;

    private Cuota cuota;

    @BeforeEach
    void setUp() {
        System.out.println("=== CONFIGURACIÓN DE CUOTA SERVICE TEST ===");

        cuota = new Cuota();
        cuota.setIdCuota(1L);
        cuota.setNumeroCuota(1);
        cuota.setFechaVencimiento(LocalDate.now().plusMonths(1));
        cuota.setSaldoPendiente(500.0);
        cuota.setEstadoCuota(EstadoCuota.PENDIENTE);
        cuota.setCapitalProgramado(1000.0);
        cuota.setInteresProgramado(100.0);
        cuota.setMoraGenerada(0.0);
        cuota.setMontoPagado(0.0);
        cuota.inicializar();

        System.out.println(" Configuración completada");
        System.out.println();
    }

    @Test
    void listarPorEstado_exito() {
        System.out.println("=== TEST: LISTAR CUOTAS POR ESTADO EXITOSO ===");

        when(cuotaRepository.findByEstadoCuota(EstadoCuota.PENDIENTE)).thenReturn(List.of(cuota));

        List<CuotaResponse> responses = cuotaService.listarPorEstado("PENDIENTE");

        assertNotNull(responses);
        assertEquals(1, responses.size());
        assertEquals(1L, responses.get(0).getIdCuota());
        assertEquals("PENDIENTE", responses.get(0).getEstadoCuota());

        System.out.println(" Lista de cuotas por estado obtenida exitosamente");
    }

    @Test
    void listarPorEstado_estadoInvalido() {
        System.out.println("=== TEST: ESTADO INVÁLIDO ===");

        assertThrows(EstadoInvalidoException.class, () -> cuotaService.listarPorEstado("INEXISTENTE"));
        System.out.println(" Excepción lanzada correctamente (estado inválido)");
    }
}