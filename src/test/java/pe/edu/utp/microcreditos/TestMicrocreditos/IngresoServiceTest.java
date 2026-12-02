package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.Ingreso;
import pe.edu.utp.microcreditos.model.enums.EstadoCliente;
import pe.edu.utp.microcreditos.record.IngresoRequest;
import pe.edu.utp.microcreditos.record.IngresoResponse;
import pe.edu.utp.microcreditos.repository.ClienteRepository;
import pe.edu.utp.microcreditos.repository.IngresoRepository;
import pe.edu.utp.microcreditos.service.impl.IngresoServiceImpl;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IngresoServiceTest {

    @Mock
    private IngresoRepository ingresoRepository;

    @Mock
    private ClienteRepository clienteRepository;

    @InjectMocks
    private IngresoServiceImpl ingresoService;

    private Cliente cliente;
    private Ingreso ingreso;
    private IngresoRequest request;

    @BeforeEach
    void setUp() {
        System.out.println("=== CONFIGURACIÓN DE INGRESO SERVICE TEST ===");

        cliente = new Cliente();
        cliente.setIdCliente(1L);
        cliente.setNombres("Juan");
        cliente.setApellidos("Perez");
        cliente.setEstadoCliente(EstadoCliente.ACTIVO);

        ingreso = new Ingreso();
        ingreso.setIdIngreso(1L);
        ingreso.setCliente(cliente);
        ingreso.setMontoMensual(8000.0);
        ingreso.setTipoIngreso("SUELDO");
        ingreso.setFuenteIngreso("Empresa ABC");
        ingreso.setFechaRegistro(LocalDate.now());

        request = new IngresoRequest();
        request.setMontoMensual(8000.0);
        request.setTipoIngreso("SUELDO");
        request.setFuenteIngreso("Empresa ABC");

        System.out.println(" Configuración completada");
        System.out.println();
    }

    @Test
    void crearIngreso_exito() {
        System.out.println("=== TEST: CREAR INGRESO EXITOSO ===");

        when(clienteRepository.findById(1L)).thenReturn(Optional.of(cliente));
        when(ingresoRepository.save(any(Ingreso.class)))
                .thenAnswer(invocation -> {
                    Ingreso i = invocation.getArgument(0);
                    i.setIdIngreso(1L);
                    return i;
                });

        IngresoResponse response = ingresoService.crearIngreso(1L, request);

        assertNotNull(response);
        assertEquals(1L, response.getIdIngreso());
        assertEquals(8000.0, response.getMontoMensual());
        assertEquals("SUELDO", response.getTipoIngreso());

        System.out.println(" Ingreso creado exitosamente");
        System.out.println("   - ID: " + response.getIdIngreso());

        verify(ingresoRepository).save(any(Ingreso.class));
    }

    @Test
    void crearIngreso_clienteInactivo() {
        System.out.println("=== TEST: CLIENTE INACTIVO ===");

        cliente.setEstadoCliente(EstadoCliente.INACTIVO);
        when(clienteRepository.findById(1L)).thenReturn(Optional.of(cliente));

        assertThrows(ReglaNegocioException.class, () -> ingresoService.crearIngreso(1L, request));
        System.out.println(" Excepción lanzada correctamente (cliente inactivo)");
        verify(ingresoRepository, never()).save(any(Ingreso.class));
    }

    @Test
    void obtenerIngresoPorId_exito() {
        System.out.println("=== TEST: OBTENER INGRESO POR ID EXITOSO ===");

        when(ingresoRepository.findById(1L)).thenReturn(Optional.of(ingreso));

        IngresoResponse response = ingresoService.obtenerIngresoPorId(1L);

        assertNotNull(response);
        assertEquals(1L, response.getIdIngreso());
        assertEquals(8000.0, response.getMontoMensual());

        System.out.println(" Ingreso obtenido exitosamente");
    }

    @Test
    void obtenerIngresoPorId_noEncontrado() {
        System.out.println("=== TEST: INGRESO NO ENCONTRADO ===");

        when(ingresoRepository.findById(1L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> ingresoService.obtenerIngresoPorId(1L));
        System.out.println(" Excepción lanzada correctamente");
    }

    @Test
    void listarIngresosPorCliente_exito() {
        System.out.println("=== TEST: LISTAR INGRESOS POR CLIENTE EXITOSO ===");

        when(clienteRepository.findById(1L)).thenReturn(Optional.of(cliente));
        when(ingresoRepository.findByCliente(cliente)).thenReturn(List.of(ingreso));

        List<IngresoResponse> responses = ingresoService.listarIngresosPorCliente(1L);

        assertNotNull(responses);
        assertEquals(1, responses.size());
        assertEquals(8000.0, responses.get(0).getMontoMensual());

        System.out.println(" Lista de ingresos obtenida exitosamente");
    }

    @Test
    void actualizarIngreso_exito() {
        System.out.println("=== TEST: ACTUALIZAR INGRESO EXITOSO ===");

        IngresoRequest updateRequest = new IngresoRequest();
        updateRequest.setMontoMensual(10000.0);
        updateRequest.setTipoIngreso("BONO");
        updateRequest.setFuenteIngreso("Empresa XYZ");

        when(ingresoRepository.findById(1L)).thenReturn(Optional.of(ingreso));
        when(ingresoRepository.save(any(Ingreso.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        IngresoResponse response = ingresoService.actualizarIngreso(1L, updateRequest);

        assertNotNull(response);
        assertEquals(10000.0, response.getMontoMensual());
        assertEquals("BONO", response.getTipoIngreso());

        System.out.println(" Ingreso actualizado exitosamente");
        verify(ingresoRepository).save(any(Ingreso.class));
    }

    @Test
    void eliminarIngreso_exito() {
        System.out.println("=== TEST: ELIMINAR INGRESO EXITOSO ===");

        when(ingresoRepository.findById(1L)).thenReturn(Optional.of(ingreso));
        doNothing().when(ingresoRepository).delete(ingreso);

        assertDoesNotThrow(() -> ingresoService.eliminarIngreso(1L));
        System.out.println(" Ingreso eliminado exitosamente");
        verify(ingresoRepository).delete(ingreso);
    }
}