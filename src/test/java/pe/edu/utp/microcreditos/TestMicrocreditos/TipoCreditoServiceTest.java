package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.TipoCredito;
import pe.edu.utp.microcreditos.record.TipoCreditoRequest;
import pe.edu.utp.microcreditos.record.TipoCreditoResponse;
import pe.edu.utp.microcreditos.repository.TipoCreditoRepository;
import pe.edu.utp.microcreditos.service.impl.TipoCreditoServiceImpl;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TipoCreditoServiceTest {

    @Mock
    private TipoCreditoRepository tipoCreditoRepository;

    @InjectMocks
    private TipoCreditoServiceImpl tipoCreditoService;

    private TipoCredito tipoCredito;
    private TipoCreditoRequest request;

    @BeforeEach
    void setUp() {
        System.out.println("=== CONFIGURACIÓN DE TIPO CRÉDITO SERVICE TEST ===");

        tipoCredito = new TipoCredito();
        tipoCredito.setIdTipoCredito(1L);
        tipoCredito.setNombre("Personal");
        tipoCredito.setDescripcion("Crédito personal");
        tipoCredito.setMontoMinimo(1000.0);
        tipoCredito.setMontoMaximo(10000.0);
        tipoCredito.setTasaInteresBase(12.0);
        tipoCredito.setPlazoMinimoMeses(6);
        tipoCredito.setPlazoMaximoMeses(36);

        request = new TipoCreditoRequest();
        request.setNombre("Personal");
        request.setDescripcion("Crédito personal");
        request.setMontoMinimo(1000.0);
        request.setMontoMaximo(10000.0);
        request.setTasaInteresBase(12.0);
        request.setPlazoMinimoMeses(6);
        request.setPlazoMaximoMeses(36);

        System.out.println(" Configuración completada");
        System.out.println();
    }

    @Test
    void listarTiposCredito_exito() {
        System.out.println("=== TEST: LISTAR TIPOS DE CRÉDITO EXITOSO ===");

        when(tipoCreditoRepository.findAll()).thenReturn(List.of(tipoCredito));

        List<TipoCreditoResponse> responses = tipoCreditoService.listarTiposCredito();

        assertNotNull(responses);
        assertEquals(1, responses.size());
        assertEquals("Personal", responses.get(0).getNombre());

        System.out.println(" Lista de tipos de crédito obtenida exitosamente");
    }

    @Test
    void obtenerTipoCreditoPorId_exito() {
        System.out.println("=== TEST: OBTENER TIPO DE CRÉDITO POR ID EXITOSO ===");

        when(tipoCreditoRepository.findById(1L)).thenReturn(Optional.of(tipoCredito));

        TipoCreditoResponse response = tipoCreditoService.obtenerTipoCreditoPorId(1L);

        assertNotNull(response);
        assertEquals(1L, response.getIdTipoCredito());
        assertEquals("Personal", response.getNombre());

        System.out.println(" Tipo de crédito obtenido exitosamente");
    }

    @Test
    void obtenerTipoCreditoPorId_noEncontrado() {
        System.out.println("=== TEST: TIPO DE CRÉDITO NO ENCONTRADO ===");

        when(tipoCreditoRepository.findById(1L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> tipoCreditoService.obtenerTipoCreditoPorId(1L));
        System.out.println(" Excepción lanzada correctamente");
    }

    @Test
    void validarCondiciones_exito() {
        System.out.println("=== TEST: VALIDAR CONDICIONES EXITOSO ===");

        when(tipoCreditoRepository.findById(1L)).thenReturn(Optional.of(tipoCredito));

        boolean resultado = tipoCreditoService.validarCondiciones(1L, 5000.0, 12);

        assertTrue(resultado);
        System.out.println(" Condiciones válidas");
    }

    @Test
    void validarCondiciones_montoFueraDeRango() {
        System.out.println("=== TEST: MONTO FUERA DE RANGO ===");

        when(tipoCreditoRepository.findById(1L)).thenReturn(Optional.of(tipoCredito));

        boolean resultado = tipoCreditoService.validarCondiciones(1L, 15000.0, 12);

        assertFalse(resultado);
        System.out.println(" Monto fuera de rango detectado");
    }

    @Test
    void validarCondiciones_plazoFueraDeRango() {
        System.out.println("=== TEST: PLAZO FUERA DE RANGO ===");

        when(tipoCreditoRepository.findById(1L)).thenReturn(Optional.of(tipoCredito));

        boolean resultado = tipoCreditoService.validarCondiciones(1L, 5000.0, 48);

        assertFalse(resultado);
        System.out.println(" Plazo fuera de rango detectado");
    }

    @Test
    void validarCondiciones_tipoCreditoNoEncontrado() {
        System.out.println("=== TEST: TIPO DE CRÉDITO NO ENCONTRADO EN VALIDACIÓN ===");

        when(tipoCreditoRepository.findById(1L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> tipoCreditoService.validarCondiciones(1L, 5000.0, 12));
        System.out.println(" Excepción lanzada correctamente");
    }

    @Test
    void crearTipoCredito_exito() {
        System.out.println("=== TEST: CREAR TIPO DE CRÉDITO EXITOSO ===");

        when(tipoCreditoRepository.findByNombre("Personal")).thenReturn(Optional.empty());
        when(tipoCreditoRepository.save(any(TipoCredito.class)))
                .thenAnswer(invocation -> {
                    TipoCredito t = invocation.getArgument(0);
                    t.setIdTipoCredito(1L);
                    return t;
                });

        TipoCreditoResponse response = tipoCreditoService.crearTipoCredito(request);

        assertNotNull(response);
        assertEquals(1L, response.getIdTipoCredito());
        assertEquals("Personal", response.getNombre());
        assertEquals(1000.0, response.getMontoMinimo());

        System.out.println(" Tipo de crédito creado exitosamente");
        System.out.println("   - ID: " + response.getIdTipoCredito());

        verify(tipoCreditoRepository).save(any(TipoCredito.class));
    }

    @Test
    void crearTipoCredito_nombreDuplicado() {
        System.out.println("=== TEST: NOMBRE DUPLICADO ===");

        when(tipoCreditoRepository.findByNombre("Personal")).thenReturn(Optional.of(tipoCredito));

        assertThrows(ReglaNegocioException.class, () -> tipoCreditoService.crearTipoCredito(request));
        System.out.println(" Excepción lanzada correctamente (nombre duplicado)");
        verify(tipoCreditoRepository, never()).save(any(TipoCredito.class));
    }

    @Test
    void actualizarTipoCredito_exito() {
        System.out.println("=== TEST: ACTUALIZAR TIPO DE CRÉDITO EXITOSO ===");

        TipoCreditoRequest updateRequest = new TipoCreditoRequest();
        updateRequest.setNombre("Premium");
        updateRequest.setDescripcion("Crédito premium");
        updateRequest.setMontoMinimo(5000.0);
        updateRequest.setMontoMaximo(20000.0);
        updateRequest.setTasaInteresBase(10.0);
        updateRequest.setPlazoMinimoMeses(12);
        updateRequest.setPlazoMaximoMeses(48);

        when(tipoCreditoRepository.findById(1L)).thenReturn(Optional.of(tipoCredito));
        when(tipoCreditoRepository.findByNombre("Premium")).thenReturn(Optional.empty());
        when(tipoCreditoRepository.save(any(TipoCredito.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        TipoCreditoResponse response = tipoCreditoService.actualizarTipoCredito(1L, updateRequest);

        assertNotNull(response);
        assertEquals("Premium", response.getNombre());
        assertEquals(5000.0, response.getMontoMinimo());
        assertEquals(10.0, response.getTasaInteresBase());

        System.out.println(" Tipo de crédito actualizado exitosamente");
        System.out.println("   - Nuevo nombre: " + response.getNombre());

        verify(tipoCreditoRepository).save(any(TipoCredito.class));
    }

    @Test
    void actualizarTipoCredito_nombreDuplicadoEnOtroTipo() {
        System.out.println("=== TEST: NOMBRE DUPLICADO EN OTRO TIPO ===");

        TipoCredito otroTipo = new TipoCredito();
        otroTipo.setIdTipoCredito(2L);
        otroTipo.setNombre("Premium");

        TipoCreditoRequest updateRequest = new TipoCreditoRequest();
        updateRequest.setNombre("Premium");
        updateRequest.setDescripcion("Crédito premium");
        updateRequest.setMontoMinimo(5000.0);
        updateRequest.setMontoMaximo(20000.0);
        updateRequest.setTasaInteresBase(10.0);
        updateRequest.setPlazoMinimoMeses(12);
        updateRequest.setPlazoMaximoMeses(48);

        when(tipoCreditoRepository.findById(1L)).thenReturn(Optional.of(tipoCredito));
        when(tipoCreditoRepository.findByNombre("Premium")).thenReturn(Optional.of(otroTipo));

        assertThrows(ReglaNegocioException.class, () -> tipoCreditoService.actualizarTipoCredito(1L, updateRequest));
        System.out.println(" Excepción lanzada correctamente (nombre duplicado en otro tipo)");
        verify(tipoCreditoRepository, never()).save(any(TipoCredito.class));
    }
}