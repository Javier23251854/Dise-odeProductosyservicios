package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.ReglaEvaluacion;
import pe.edu.utp.microcreditos.model.TipoCredito;
import pe.edu.utp.microcreditos.model.enums.EstadoRegla;
import pe.edu.utp.microcreditos.record.ReglaEvaluacionRequest;
import pe.edu.utp.microcreditos.record.ReglaEvaluacionResponse;
import pe.edu.utp.microcreditos.repository.ReglaEvaluacionRepository;
import pe.edu.utp.microcreditos.repository.TipoCreditoRepository;
import pe.edu.utp.microcreditos.service.impl.ReglaEvaluacionServiceImpl;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReglaEvaluacionServiceTest {

    @Mock
    private ReglaEvaluacionRepository reglaEvaluacionRepository;

    @Mock
    private TipoCreditoRepository tipoCreditoRepository;

    @InjectMocks
    private ReglaEvaluacionServiceImpl reglaEvaluacionService;

    private TipoCredito tipoCredito;
    private ReglaEvaluacion regla;
    private ReglaEvaluacionRequest request;

    @BeforeEach
    void setUp() {
        System.out.println("=== CONFIGURACIÓN DE REGLA EVALUACION SERVICE TEST ===");

        tipoCredito = new TipoCredito();
        tipoCredito.setIdTipoCredito(1L);
        tipoCredito.setNombre("Personal");

        regla = new ReglaEvaluacion();
        regla.setIdReglaEvaluacion(1L);
        regla.setNombreRegla("Regla Estándar");
        regla.setDescripcion("Regla de evaluación para créditos personales");
        regla.setIngresoMinimo(3000.0);
        regla.setPuntajeMinimo(60);
        regla.setDeudaMaximaPermitida(5000.0);
        regla.setEdadMinima(18);
        regla.setEdadMaxima(70);
        regla.setEstadoRegla(EstadoRegla.ACTIVA);
        regla.setTipoCredito(tipoCredito);

        request = new ReglaEvaluacionRequest();
        request.setNombreRegla("Regla Estándar");
        request.setDescripcion("Regla de evaluación para créditos personales");
        request.setIngresoMinimo(3000.0);
        request.setPuntajeMinimo(60);
        request.setDeudaMaximaPermitida(5000.0);
        request.setEdadMinima(18);
        request.setEdadMaxima(70);
        request.setEstadoRegla(EstadoRegla.ACTIVA);
        request.setIdTipoCredito(1L);

        System.out.println(" Configuración completada");
        System.out.println();
    }

    @Test
    void crearRegla_exito() {
        System.out.println("=== TEST: CREAR REGLA EXITOSA ===");

        when(tipoCreditoRepository.findById(1L)).thenReturn(Optional.of(tipoCredito));
        when(reglaEvaluacionRepository.findByTipoCreditoAndEstadoRegla(tipoCredito, EstadoRegla.ACTIVA))
                .thenReturn(Optional.empty());
        when(reglaEvaluacionRepository.save(any(ReglaEvaluacion.class)))
                .thenAnswer(invocation -> {
                    ReglaEvaluacion r = invocation.getArgument(0);
                    r.setIdReglaEvaluacion(1L);
                    return r;
                });

        ReglaEvaluacionResponse response = reglaEvaluacionService.crearRegla(request);

        assertNotNull(response);
        assertEquals(1L, response.getIdReglaEvaluacion());
        assertEquals("Regla Estándar", response.getNombreRegla());
        assertEquals(3000.0, response.getIngresoMinimo());
        assertEquals("ACTIVA", response.getEstadoRegla().name());

        System.out.println(" Regla creada exitosamente");
        System.out.println("   - ID: " + response.getIdReglaEvaluacion());
        System.out.println("   - Estado: " + response.getEstadoRegla());

        verify(reglaEvaluacionRepository).save(any(ReglaEvaluacion.class));
    }

    @Test
    void crearRegla_tipoCreditoNoEncontrado() {
        System.out.println("=== TEST: TIPO CRÉDITO NO ENCONTRADO ===");

        when(tipoCreditoRepository.findById(1L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> reglaEvaluacionService.crearRegla(request));
        System.out.println(" Excepción lanzada correctamente");
        verify(reglaEvaluacionRepository, never()).save(any(ReglaEvaluacion.class));
    }

    @Test
    void crearRegla_yaExisteActiva() {
        System.out.println("=== TEST: YA EXISTE REGLA ACTIVA ===");

        when(tipoCreditoRepository.findById(1L)).thenReturn(Optional.of(tipoCredito));
        when(reglaEvaluacionRepository.findByTipoCreditoAndEstadoRegla(tipoCredito, EstadoRegla.ACTIVA))
                .thenReturn(Optional.of(regla));

        assertThrows(ReglaNegocioException.class, () -> reglaEvaluacionService.crearRegla(request));
        System.out.println(" Excepción lanzada correctamente (regla activa ya existe)");
        verify(reglaEvaluacionRepository, never()).save(any(ReglaEvaluacion.class));
    }

    @Test
    void obtenerReglaPorId_exito() {
        System.out.println("=== TEST: OBTENER REGLA POR ID EXITOSA ===");

        when(reglaEvaluacionRepository.findById(1L)).thenReturn(Optional.of(regla));

        ReglaEvaluacionResponse response = reglaEvaluacionService.obtenerReglaPorId(1L);

        assertNotNull(response);
        assertEquals(1L, response.getIdReglaEvaluacion());
        assertEquals("Regla Estándar", response.getNombreRegla());

        System.out.println(" Regla obtenida exitosamente");
    }

    @Test
    void obtenerReglaPorId_noEncontrada() {
        System.out.println("=== TEST: REGLA NO ENCONTRADA ===");

        when(reglaEvaluacionRepository.findById(1L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> reglaEvaluacionService.obtenerReglaPorId(1L));
        System.out.println(" Excepción lanzada correctamente");
    }

    @Test
    void listarReglas_exito() {
        System.out.println("=== TEST: LISTAR REGLAS EXITOSO ===");

        when(reglaEvaluacionRepository.findAll()).thenReturn(List.of(regla));

        List<ReglaEvaluacionResponse> responses = reglaEvaluacionService.listarReglas();

        assertNotNull(responses);
        assertEquals(1, responses.size());
        assertEquals("Regla Estándar", responses.get(0).getNombreRegla());

        System.out.println(" Lista de reglas obtenida exitosamente");
    }

    @Test
    void listarReglasPorTipoCredito_exito() {
        System.out.println("=== TEST: LISTAR REGLAS POR TIPO CRÉDITO EXITOSO ===");

        when(tipoCreditoRepository.findById(1L)).thenReturn(Optional.of(tipoCredito));
        when(reglaEvaluacionRepository.findByTipoCredito(tipoCredito)).thenReturn(List.of(regla));

        List<ReglaEvaluacionResponse> responses = reglaEvaluacionService.listarReglasPorTipoCredito(1L);

        assertNotNull(responses);
        assertEquals(1, responses.size());
        assertEquals("Regla Estándar", responses.get(0).getNombreRegla());

        System.out.println(" Lista de reglas por tipo crédito obtenida exitosamente");
    }

    @Test
    void actualizarRegla_exito() {
        System.out.println("=== TEST: ACTUALIZAR REGLA EXITOSA ===");

        ReglaEvaluacionRequest updateRequest = new ReglaEvaluacionRequest();
        updateRequest.setNombreRegla("Regla Premium");
        updateRequest.setDescripcion("Regla actualizada");
        updateRequest.setIngresoMinimo(5000.0);
        updateRequest.setPuntajeMinimo(70);
        updateRequest.setDeudaMaximaPermitida(3000.0);
        updateRequest.setEdadMinima(21);
        updateRequest.setEdadMaxima(65);
        updateRequest.setEstadoRegla(EstadoRegla.ACTIVA);
        updateRequest.setIdTipoCredito(1L);

        when(reglaEvaluacionRepository.findById(1L)).thenReturn(Optional.of(regla));
        when(tipoCreditoRepository.findById(1L)).thenReturn(Optional.of(tipoCredito));
        when(reglaEvaluacionRepository.findByTipoCreditoAndEstadoRegla(tipoCredito, EstadoRegla.ACTIVA))
                .thenReturn(Optional.of(regla));
        when(reglaEvaluacionRepository.save(any(ReglaEvaluacion.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ReglaEvaluacionResponse response = reglaEvaluacionService.actualizarRegla(1L, updateRequest);

        assertNotNull(response);
        assertEquals("Regla Premium", response.getNombreRegla());
        assertEquals(5000.0, response.getIngresoMinimo());

        System.out.println(" Regla actualizada exitosamente");
        System.out.println("   - Nuevo nombre: " + response.getNombreRegla());

        verify(reglaEvaluacionRepository).save(any(ReglaEvaluacion.class));
    }

    @Test
    void eliminarRegla_exito() {
        System.out.println("=== TEST: ELIMINAR REGLA (DESACTIVAR) EXITOSA ===");

        when(reglaEvaluacionRepository.findById(1L)).thenReturn(Optional.of(regla));
        when(reglaEvaluacionRepository.save(any(ReglaEvaluacion.class))).thenAnswer(invocation -> invocation.getArgument(0));

        reglaEvaluacionService.eliminarRegla(1L);

        assertEquals(EstadoRegla.INACTIVA, regla.getEstadoRegla());
        System.out.println(" Regla desactivada exitosamente");
        verify(reglaEvaluacionRepository).save(any(ReglaEvaluacion.class));
    }
}