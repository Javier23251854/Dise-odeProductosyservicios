package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.Empleo;
import pe.edu.utp.microcreditos.record.EmpleoRequest;
import pe.edu.utp.microcreditos.record.EmpleoResponse;
import pe.edu.utp.microcreditos.repository.ClienteRepository;
import pe.edu.utp.microcreditos.repository.EmpleoRepository;
import pe.edu.utp.microcreditos.service.impl.EmpleoServiceImpl;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmpleoServiceCoberturaTest {

    private static final Long ID_CLIENTE = 1L;
    private static final Long ID_EMPLEO = 10L;
    private static final String EMPRESA_BASE =
            "Empresa SAC";
    private static final String CARGO_BASE =
            "Analista";
    private static final String CONTRATO_INDEFINIDO =
            "INDEFINIDO";

    @Mock
    private EmpleoRepository empleoRepository;

    @Mock
    private ClienteRepository clienteRepository;

    private EmpleoServiceImpl empleoService;
    private Cliente cliente;
    private Empleo empleo;
    private EmpleoRequest request;

    @BeforeEach
    void setUp() {
        empleoService = new EmpleoServiceImpl(
                empleoRepository,
                clienteRepository
        );

        cliente = new Cliente();
        cliente.setIdCliente(ID_CLIENTE);

        empleo = new Empleo();
        empleo.setIdEmpleo(ID_EMPLEO);
        empleo.setEmpresa(EMPRESA_BASE);
        empleo.setCargo(CARGO_BASE);
        empleo.setTipoContrato(CONTRATO_INDEFINIDO);
        empleo.setAntiguedadMeses(24);
        empleo.setSueldoMensual(3500.0);
        empleo.setCliente(cliente);

        request = new EmpleoRequest();
        request.setEmpresa(EMPRESA_BASE);
        request.setCargo(CARGO_BASE);
        request.setTipoContrato(CONTRATO_INDEFINIDO);
        request.setAntiguedadMeses(24);
        request.setSueldoMensual(3500.0);
    }

    @Test
    void crearEmpleo_asociaClienteYMapeaRespuesta() {
        when(clienteRepository.findById(ID_CLIENTE))
                .thenReturn(Optional.of(cliente));

        when(empleoRepository.save(any(Empleo.class)))
                .thenAnswer(invocation -> {
                    Empleo guardado =
                            invocation.getArgument(0);
                    guardado.setIdEmpleo(ID_EMPLEO);
                    return guardado;
                });

        EmpleoResponse response =
                empleoService.crearEmpleo(
                        ID_CLIENTE,
                        request
                );

        assertEquals(ID_EMPLEO, response.getIdEmpleo());
        assertEquals(EMPRESA_BASE, response.getEmpresa());
        assertEquals(CARGO_BASE, response.getCargo());
        assertEquals(
                CONTRATO_INDEFINIDO,
                response.getTipoContrato()
        );
        assertEquals(24, response.getAntiguedadMeses());
        assertEquals(3500.0, response.getSueldoMensual());
        assertEquals(1, cliente.getEmpleos().size());
        assertSame(
                cliente,
                cliente.getEmpleos()
                        .getFirst()
                        .getCliente()
        );
    }

    @Test
    void crearEmpleo_rechazaClienteInexistente() {
        when(clienteRepository.findById(ID_CLIENTE))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> empleoService.crearEmpleo(
                        ID_CLIENTE,
                        request
                )
        );
    }

    @Test
    void obtenerEmpleoPorId_mapeaEntidad() {
        when(empleoRepository.findById(ID_EMPLEO))
                .thenReturn(Optional.of(empleo));

        EmpleoResponse response =
                empleoService.obtenerEmpleoPorId(
                        ID_EMPLEO
                );

        assertEquals(ID_EMPLEO, response.getIdEmpleo());
        assertEquals(3500.0, response.getSueldoMensual());
    }

    @Test
    void obtenerEmpleoPorId_rechazaIdInexistente() {
        when(empleoRepository.findById(ID_EMPLEO))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> empleoService.obtenerEmpleoPorId(
                        ID_EMPLEO
                )
        );
    }

    @Test
    void listarEmpleosPorCliente_mapeaTodos() {
        Empleo segundo = new Empleo();
        segundo.setIdEmpleo(11L);
        segundo.setEmpresa("Otra Empresa");
        segundo.setCargo("Supervisor");
        segundo.setTipoContrato("PLAZO_FIJO");
        segundo.setAntiguedadMeses(12);
        segundo.setSueldoMensual(2800.0);
        segundo.setCliente(cliente);

        when(clienteRepository.findById(ID_CLIENTE))
                .thenReturn(Optional.of(cliente));

        when(empleoRepository.findByCliente(cliente))
                .thenReturn(List.of(empleo, segundo));

        List<EmpleoResponse> responses =
                empleoService.listarEmpleosPorCliente(
                        ID_CLIENTE
                );

        assertEquals(2, responses.size());
        assertEquals(
                ID_EMPLEO,
                responses.getFirst().getIdEmpleo()
        );
        assertEquals(
                11L,
                responses.get(1).getIdEmpleo()
        );
    }

    @Test
    void listarEmpleosPorCliente_rechazaClienteInexistente() {
        when(clienteRepository.findById(ID_CLIENTE))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> empleoService.listarEmpleosPorCliente(
                        ID_CLIENTE
                )
        );
    }

    @Test
    void actualizarEmpleo_modificaYPersiste() {
        EmpleoRequest actualizacion =
                new EmpleoRequest();

        actualizacion.setEmpresa("Empresa Nueva");
        actualizacion.setCargo("Jefe");
        actualizacion.setTipoContrato(CONTRATO_INDEFINIDO);
        actualizacion.setAntiguedadMeses(30);
        actualizacion.setSueldoMensual(5000.0);

        when(empleoRepository.findById(ID_EMPLEO))
                .thenReturn(Optional.of(empleo));

        when(empleoRepository.save(empleo))
                .thenReturn(empleo);

        EmpleoResponse response =
                empleoService.actualizarEmpleo(
                        ID_EMPLEO,
                        actualizacion
                );

        assertEquals("Empresa Nueva", response.getEmpresa());
        assertEquals("Jefe", response.getCargo());
        assertEquals(5000.0, response.getSueldoMensual());
        verify(empleoRepository).save(empleo);
    }

    @Test
    void actualizarEmpleo_rechazaIdInexistente() {
        when(empleoRepository.findById(ID_EMPLEO))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> empleoService.actualizarEmpleo(
                        ID_EMPLEO,
                        request
                )
        );
    }

    @Test
    void eliminarEmpleo_eliminaEntidadExistente() {
        when(empleoRepository.findById(ID_EMPLEO))
                .thenReturn(Optional.of(empleo));

        empleoService.eliminarEmpleo(ID_EMPLEO);

        verify(empleoRepository).delete(empleo);
    }

    @Test
    void eliminarEmpleo_rechazaIdInexistente() {
        when(empleoRepository.findById(ID_EMPLEO))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> empleoService.eliminarEmpleo(
                        ID_EMPLEO
                )
        );
    }
}
