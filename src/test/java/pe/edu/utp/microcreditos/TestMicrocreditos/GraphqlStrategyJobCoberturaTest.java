package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.utp.microcreditos.config.ParametrosNegocio;
import pe.edu.utp.microcreditos.graphql.MicrocreditoQueryController;
import pe.edu.utp.microcreditos.job.ProcesadorMorasJob;
import pe.edu.utp.microcreditos.patron.strategy
        .MoraPorcentajeSaldoStrategy;
import pe.edu.utp.microcreditos.record.ClienteResponse;
import pe.edu.utp.microcreditos.record.CreditoResponse;
import pe.edu.utp.microcreditos.service.ClienteService;
import pe.edu.utp.microcreditos.service.CreditoService;
import pe.edu.utp.microcreditos.service.MoraService;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GraphqlStrategyJobCoberturaTest {

    private static final Long ID_CLIENTE = 1L;
    private static final Long ID_CREDITO = 2L;
    private static final String CODIGO_CLIENTE =
            "CLI-001";
    private static final String NUMERO_CREDITO =
            "CRED-2026-000002";
    private static final String ESTADO_CREDITO =
            "DESEMBOLSADO";
    private static final BigDecimal CERO_MONETARIO =
            new BigDecimal("0.00");
    private static final BigDecimal SALDO_BASE =
            new BigDecimal("1000.00");

    @Mock
    private ClienteService clienteService;

    @Mock
    private CreditoService creditoService;

    @Mock
    private MoraService moraService;

    @Mock
    private ParametrosNegocio parametrosNegocio;

    private MicrocreditoQueryController graphqlController;
    private MoraPorcentajeSaldoStrategy strategy;

    @BeforeEach
    void setUp() {
        graphqlController =
                new MicrocreditoQueryController(
                        clienteService,
                        creditoService
                );

        strategy =
                new MoraPorcentajeSaldoStrategy(
                        parametrosNegocio
                );
    }

    @Test
    void graphql_delegaLasCincoConsultas() {
        ClienteResponse cliente =
                new ClienteResponse();

        ClienteResponse clientePorCodigo =
                new ClienteResponse();

        CreditoResponse credito =
                new CreditoResponse();

        CreditoResponse creditoPorNumero =
                new CreditoResponse();

        List<CreditoResponse> creditos =
                List.of(new CreditoResponse());

        when(clienteService.obtenerClientePorId(
                ID_CLIENTE
        )).thenReturn(cliente);

        when(clienteService.buscarPorCodigo(
                CODIGO_CLIENTE
        )).thenReturn(clientePorCodigo);

        when(creditoService.obtenerCreditoPorId(
                ID_CREDITO
        )).thenReturn(credito);

        when(creditoService.buscarPorNumeroCredito(
                NUMERO_CREDITO
        )).thenReturn(creditoPorNumero);

        when(creditoService.listarPorEstado(
                ESTADO_CREDITO
        )).thenReturn(creditos);

        assertSame(
                cliente,
                graphqlController.cliente(ID_CLIENTE)
        );

        assertSame(
                clientePorCodigo,
                graphqlController.clientePorCodigo(
                        CODIGO_CLIENTE
                )
        );

        assertSame(
                credito,
                graphqlController.credito(ID_CREDITO)
        );

        assertSame(
                creditoPorNumero,
                graphqlController.creditoPorNumero(
                        NUMERO_CREDITO
                )
        );

        assertSame(
                creditos,
                graphqlController.creditosPorEstado(
                        ESTADO_CREDITO
                )
        );
    }

    @Test
    void estrategiaPorcentual_retornaCeroConEntradasInvalidas() {
        BigDecimal saldoCero = BigDecimal.ZERO;
        BigDecimal saldoNegativo =
                new BigDecimal("-1.00");

        assertEquals(
                CERO_MONETARIO,
                strategy.calcular(null, 5)
        );

        assertEquals(
                CERO_MONETARIO,
                strategy.calcular(saldoCero, 5)
        );

        assertEquals(
                CERO_MONETARIO,
                strategy.calcular(saldoNegativo, 5)
        );

        assertEquals(
                CERO_MONETARIO,
                strategy.calcular(
                        SALDO_BASE,
                        0
                )
        );

        assertEquals(
                CERO_MONETARIO,
                strategy.calcular(
                        SALDO_BASE,
                        -1
                )
        );
    }

    @Test
    void estrategiaPorcentual_calculaMoraValida() {
        when(parametrosNegocio
                .getPorcentajeMoraSaldo())
                .thenReturn(0.03);

        BigDecimal resultado =
                strategy.calcular(
                        SALDO_BASE,
                        2
                );

        assertEquals(
                new BigDecimal("60.00"),
                resultado
        );
    }

    @Test
    void jobProcesaMorasYControlaExcepcion() {
        ProcesadorMorasJob job =
                new ProcesadorMorasJob(moraService);

        job.procesarMorasDiarias();

        verify(moraService)
                .actualizarMoraDeCuotasVencidas();

        doThrow(
                new IllegalStateException(
                        "Fallo controlado"
                )
        ).when(moraService)
                .actualizarMoraDeCuotasVencidas();

        assertDoesNotThrow(
                job::procesarMorasDiarias
        );
    }
}
