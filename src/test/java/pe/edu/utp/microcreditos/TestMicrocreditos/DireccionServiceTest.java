package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.Direccion;
import pe.edu.utp.microcreditos.record.DireccionRequest;
import pe.edu.utp.microcreditos.record.DireccionResponse;
import pe.edu.utp.microcreditos.repository.ClienteRepository;
import pe.edu.utp.microcreditos.repository.DireccionRepository;
import pe.edu.utp.microcreditos.service.impl.DireccionServiceImpl;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DireccionServiceTest {

    @Mock
    private DireccionRepository direccionRepository;

    @Mock
    private ClienteRepository clienteRepository;

    @InjectMocks
    private DireccionServiceImpl direccionService;

    private Cliente cliente;
    private Direccion direccion;
    private DireccionRequest request;

    @BeforeEach
    void setUp() {
        System.out.println("=== CONFIGURACIÓN DE DIRECCION SERVICE TEST ===");

        cliente = new Cliente();
        cliente.setIdCliente(1L);
        cliente.setNombres("Juan");
        cliente.setApellidos("Perez");

        direccion = new Direccion();
        direccion.setIdDireccion(1L);
        direccion.setCliente(cliente);
        direccion.setDepartamento("Lima");
        direccion.setProvincia("Lima");
        direccion.setDistrito("Miraflores");
        direccion.setDireccionDetalle("Av. Principal 123");
        direccion.setReferencia("Frente al parque");

        request = new DireccionRequest();
        request.setDepartamento("Lima");
        request.setProvincia("Lima");
        request.setDistrito("Miraflores");
        request.setDireccionDetalle("Av. Principal 123");
        request.setReferencia("Frente al parque");

        System.out.println(" Configuración completada");
        System.out.println();
    }

    @Test
    void agregarDireccion_exito() {
        System.out.println("=== TEST: AGREGAR DIRECCION EXITOSA ===");

        when(clienteRepository.findById(1L)).thenReturn(Optional.of(cliente));
        when(direccionRepository.save(any(Direccion.class)))
                .thenAnswer(invocation -> {
                    Direccion d = invocation.getArgument(0);
                    d.setIdDireccion(1L);
                    return d;
                });

        DireccionResponse response = direccionService.agregarDireccion(1L, request);

        assertNotNull(response);
        assertEquals(1L, response.getIdDireccion());
        assertEquals("Lima", response.getDepartamento());
        assertEquals("Miraflores", response.getDistrito());

        System.out.println(" Dirección agregada exitosamente");
        System.out.println("   - ID: " + response.getIdDireccion());

        verify(direccionRepository).save(any(Direccion.class));
    }

    @Test
    void obtenerDireccionPorId_exito() {
        System.out.println("=== TEST: OBTENER DIRECCION POR ID EXITOSA ===");

        when(direccionRepository.findById(1L)).thenReturn(Optional.of(direccion));

        DireccionResponse response = direccionService.obtenerDireccionPorId(1L);

        assertNotNull(response);
        assertEquals(1L, response.getIdDireccion());
        assertEquals("Av. Principal 123", response.getDireccionDetalle());

        System.out.println(" Dirección obtenida exitosamente");
    }

    @Test
    void obtenerDireccionPorId_noEncontrada() {
        System.out.println("=== TEST: DIRECCION NO ENCONTRADA ===");

        when(direccionRepository.findById(1L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> direccionService.obtenerDireccionPorId(1L));
        System.out.println(" Excepción lanzada correctamente");
    }

    @Test
    void listarDireccionesPorCliente_exito() {
        System.out.println("=== TEST: LISTAR DIRECCIONES POR CLIENTE EXITOSO ===");

        when(clienteRepository.findById(1L)).thenReturn(Optional.of(cliente));
        when(direccionRepository.findByCliente(cliente)).thenReturn(List.of(direccion));

        List<DireccionResponse> responses = direccionService.listarDireccionesPorCliente(1L);

        assertNotNull(responses);
        assertEquals(1, responses.size());
        assertEquals("Av. Principal 123", responses.get(0).getDireccionDetalle());

        System.out.println(" Lista de direcciones obtenida exitosamente");
    }

    @Test
    void actualizarDireccion_exito() {
        System.out.println("=== TEST: ACTUALIZAR DIRECCION EXITOSA ===");

        DireccionRequest updateRequest = new DireccionRequest();
        updateRequest.setDepartamento("Callao");
        updateRequest.setProvincia("Callao");
        updateRequest.setDistrito("La Perla");
        updateRequest.setDireccionDetalle("Av. La Marina 456");
        updateRequest.setReferencia("Frente al colegio");

        when(direccionRepository.findById(1L)).thenReturn(Optional.of(direccion));
        when(direccionRepository.save(any(Direccion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        DireccionResponse response = direccionService.actualizarDireccion(1L, updateRequest);

        assertNotNull(response);
        assertEquals("Callao", response.getDepartamento());
        assertEquals("Av. La Marina 456", response.getDireccionDetalle());

        System.out.println(" Dirección actualizada exitosamente");
        verify(direccionRepository).save(any(Direccion.class));
    }

    @Test
    void eliminarDireccion_exito() {
        System.out.println("=== TEST: ELIMINAR DIRECCION EXITOSA ===");

        // CORRECCIÓN: Usar findById en lugar de existsById
        when(direccionRepository.findById(1L)).thenReturn(Optional.of(direccion));
        doNothing().when(direccionRepository).delete(direccion);

        assertDoesNotThrow(() -> direccionService.eliminarDireccion(1L));
        System.out.println(" Dirección eliminada exitosamente");
        verify(direccionRepository).delete(direccion);
    }
}