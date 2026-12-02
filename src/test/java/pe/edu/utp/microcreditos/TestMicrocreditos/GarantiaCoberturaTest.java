package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Credito;
import pe.edu.utp.microcreditos.model.Garantia;
import pe.edu.utp.microcreditos.model.enums.EstadoCredito;
import pe.edu.utp.microcreditos.model.enums.EstadoGarantia;
import pe.edu.utp.microcreditos.model.enums.TipoGarantia;
import pe.edu.utp.microcreditos.record.GarantiaRequest;
import pe.edu.utp.microcreditos.record.GarantiaResponse;
import pe.edu.utp.microcreditos.repository.CreditoRepository;
import pe.edu.utp.microcreditos.repository.GarantiaRepository;
import pe.edu.utp.microcreditos.service.impl.GarantiaServiceImpl;

import java.math.BigDecimal;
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
class GarantiaCoberturaTest {

    private static final Long ID_CREDITO = 1L;
    private static final Long ID_GARANTIA = 10L;

    @Mock
    private GarantiaRepository garantiaRepository;

    @Mock
    private CreditoRepository creditoRepository;

    private GarantiaServiceImpl garantiaService;
    private Credito credito;
    private Garantia garantia;
    private GarantiaRequest request;

    @BeforeEach
    void setUp() {
        garantiaService = new GarantiaServiceImpl(
                garantiaRepository,
                creditoRepository
        );

        credito = new Credito();
        credito.setIdCredito(ID_CREDITO);
        credito.setNumeroCredito("CRED-2026-000001");
        credito.setEstadoCredito(
                EstadoCredito.DESEMBOLSADO
        );

        garantia = new Garantia();
        garantia.setIdGarantia(ID_GARANTIA);
        garantia.setTipoGarantia(
                TipoGarantia.INMUEBLE
        );
        garantia.setDescripcion("Local comercial");
        garantia.setValorComercial(25000.0);
        garantia.setEstadoGarantia(
                EstadoGarantia.ACTIVA
        );
        garantia.setCredito(credito);

        request = new GarantiaRequest();
        request.setIdCredito(ID_CREDITO);
        request.setTipoGarantia(
                TipoGarantia.INMUEBLE
        );
        request.setDescripcion("Local comercial");
        request.setValorComercial(25000.0);
    }

    @Test
    void registrarGarantia_creaGarantiaActiva() {
        when(creditoRepository.findById(ID_CREDITO))
                .thenReturn(Optional.of(credito));

        when(garantiaRepository.save(
                any(Garantia.class)
        )).thenAnswer(invocation -> {
            Garantia guardada =
                    invocation.getArgument(0);
            guardada.setIdGarantia(ID_GARANTIA);
            return guardada;
        });

        GarantiaResponse response =
                garantiaService.registrarGarantia(
                        request
                );

        assertEquals(
                ID_GARANTIA,
                response.getIdGarantia()
        );
        assertEquals(
                EstadoGarantia.ACTIVA,
                response.getEstadoGarantia()
        );
        assertEquals(
                ID_CREDITO,
                response.getIdCredito()
        );
        assertEquals(
                "CRED-2026-000001",
                response.getNumeroCredito()
        );
    }

    @Test
    void registrarGarantia_rechazaCreditoCancelado() {
        credito.setEstadoCredito(
                EstadoCredito.CANCELADO
        );

        when(creditoRepository.findById(ID_CREDITO))
                .thenReturn(Optional.of(credito));

        assertThrows(
                ReglaNegocioException.class,
                () -> garantiaService.registrarGarantia(
                        request
                )
        );

        verify(
                garantiaRepository,
                never()
        ).save(any(Garantia.class));
    }

    @Test
    void registrarGarantia_rechazaCreditoInexistente() {
        when(creditoRepository.findById(ID_CREDITO))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> garantiaService.registrarGarantia(
                        request
                )
        );
    }

    @Test
    void obtenerYListarGarantias_mapeanEntidades() {
        when(garantiaRepository.findById(ID_GARANTIA))
                .thenReturn(Optional.of(garantia));

        when(creditoRepository.findById(ID_CREDITO))
                .thenReturn(Optional.of(credito));

        when(garantiaRepository.findByCredito(credito))
                .thenReturn(List.of(garantia));

        GarantiaResponse individual =
                garantiaService.obtenerGarantiaPorId(
                        ID_GARANTIA
                );

        List<GarantiaResponse> lista =
                garantiaService.listarGarantiasPorCredito(
                        ID_CREDITO
                );

        assertEquals(
                ID_GARANTIA,
                individual.getIdGarantia()
        );
        assertEquals(1, lista.size());
        assertEquals(
                ID_GARANTIA,
                lista.getFirst().getIdGarantia()
        );
    }

    @Test
    void obtenerGarantia_rechazaIdInexistente() {
        when(garantiaRepository.findById(ID_GARANTIA))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> garantiaService.obtenerGarantiaPorId(
                        ID_GARANTIA
                )
        );
    }

    @Test
    void listarGarantias_rechazaCreditoInexistente() {
        when(creditoRepository.findById(ID_CREDITO))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> garantiaService.listarGarantiasPorCredito(
                        ID_CREDITO
                )
        );
    }

    @Test
    void actualizarValor_modificaYPersiste() {
        when(garantiaRepository.findById(ID_GARANTIA))
                .thenReturn(Optional.of(garantia));

        when(garantiaRepository.save(garantia))
                .thenReturn(garantia);

        GarantiaResponse response =
                garantiaService.actualizarValorGarantia(
                        ID_GARANTIA,
                        30000.0
                );

        assertEquals(
                30000.0,
                response.getValorComercial()
        );
        verify(garantiaRepository).save(garantia);
    }

    @Test
    void actualizarValor_rechazaIdInexistente() {
        when(garantiaRepository.findById(ID_GARANTIA))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> garantiaService.actualizarValorGarantia(
                        ID_GARANTIA,
                        30000.0
                )
        );
    }

    @Test
    void liberarGarantia_cambiaEstado() {
        when(garantiaRepository.findById(ID_GARANTIA))
                .thenReturn(Optional.of(garantia));

        when(garantiaRepository.save(garantia))
                .thenReturn(garantia);

        GarantiaResponse response =
                garantiaService.liberarGarantia(
                        ID_GARANTIA
                );

        assertEquals(
                EstadoGarantia.LIBERADA,
                response.getEstadoGarantia()
        );
    }

    @Test
    void liberarGarantia_rechazaGarantiaNoActiva() {
        garantia.setEstadoGarantia(
                EstadoGarantia.LIBERADA
        );

        when(garantiaRepository.findById(ID_GARANTIA))
                .thenReturn(Optional.of(garantia));

        assertThrows(
                ReglaNegocioException.class,
                () -> garantiaService.liberarGarantia(
                        ID_GARANTIA
                )
        );
    }

    @Test
    void liberarGarantia_rechazaIdInexistente() {
        when(garantiaRepository.findById(ID_GARANTIA))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> garantiaService.liberarGarantia(
                        ID_GARANTIA
                )
        );
    }

    @Test
    void dominioGarantia_cubreValoresYEstados() {
        Garantia dominio = new Garantia();

        dominio.setValorComercial(
                new BigDecimal("1000.126")
        );
        assertEquals(
                new BigDecimal("1000.13"),
                dominio.getValorComercial()
        );

        dominio.setValorComercial(2000.555);
        assertEquals(
                new BigDecimal("2000.56"),
                dominio.getValorComercial()
        );

        dominio.actualizarValor(3000.0);
        assertEquals(
                new BigDecimal("3000.00"),
                dominio.getValorComercial()
        );

        dominio.actualizarValor(
                new BigDecimal("4500.50")
        );
        assertEquals(
                new BigDecimal("4500.50"),
                dominio.getValorComercial()
        );

        dominio.setEstadoGarantia(
                EstadoGarantia.ACTIVA
        );
        assertTrue(dominio.estaActiva());

        dominio.setEstadoGarantia(
                EstadoGarantia.EJECUTADA
        );
        assertFalse(dominio.estaActiva());
    }

    @Test
    void dominioGarantia_rechazaValoresInvalidos() {
        Garantia dominio = new Garantia();
        BigDecimal valorNulo = null;
        BigDecimal valorCero = BigDecimal.ZERO;
        BigDecimal valorNegativo =
                new BigDecimal("-0.01");

        assertThrows(
                IllegalArgumentException.class,
                () -> dominio.actualizarValor(
                        valorNulo
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> dominio.actualizarValor(
                        valorCero
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> dominio.actualizarValor(
                        valorNegativo
                )
        );
    }
}
