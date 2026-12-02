package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import pe.edu.utp.microcreditos.controller.ContratoCreditoController;
import pe.edu.utp.microcreditos.controller.CuotaController;
import pe.edu.utp.microcreditos.controller.DesembolsoController;
import pe.edu.utp.microcreditos.controller.GarantiaController;
import pe.edu.utp.microcreditos.controller.HistorialCreditoController;
import pe.edu.utp.microcreditos.controller.PerfilClienteController;
import pe.edu.utp.microcreditos.controller.ProcesoAprobacionController;
import pe.edu.utp.microcreditos.controller.ReglaEvaluacionController;
import pe.edu.utp.microcreditos.controller.TipoCreditoController;
import pe.edu.utp.microcreditos.patron.facade.ProcesoAprobacionFacade;
import pe.edu.utp.microcreditos.record.ContratoCreditoRequest;
import pe.edu.utp.microcreditos.record.ContratoCreditoResponse;
import pe.edu.utp.microcreditos.record.CuotaResponse;
import pe.edu.utp.microcreditos.record.DesembolsoRequest;
import pe.edu.utp.microcreditos.record.DesembolsoResponse;
import pe.edu.utp.microcreditos.record.GarantiaRequest;
import pe.edu.utp.microcreditos.record.GarantiaResponse;
import pe.edu.utp.microcreditos.record.HistorialCreditoRequest;
import pe.edu.utp.microcreditos.record.HistorialCreditoResponse;
import pe.edu.utp.microcreditos.record.PerfilCrediticioResponse;
import pe.edu.utp.microcreditos.record.ProcesoAprobacionResponse;
import pe.edu.utp.microcreditos.record.ReglaEvaluacionRequest;
import pe.edu.utp.microcreditos.record.ReglaEvaluacionResponse;
import pe.edu.utp.microcreditos.record.SolicitudCreditoRequest;
import pe.edu.utp.microcreditos.record.TipoCreditoRequest;
import pe.edu.utp.microcreditos.record.TipoCreditoResponse;
import pe.edu.utp.microcreditos.service.ContratoCreditoService;
import pe.edu.utp.microcreditos.service.CuotaService;
import pe.edu.utp.microcreditos.service.DesembolsoService;
import pe.edu.utp.microcreditos.service.GarantiaService;
import pe.edu.utp.microcreditos.service.HistorialCreditoService;
import pe.edu.utp.microcreditos.service.PerfilClienteService;
import pe.edu.utp.microcreditos.service.ReglaEvaluacionService;
import pe.edu.utp.microcreditos.service.TipoCreditoService;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ControladoresCreditoCoberturaTest {

    private static final Long ID_RECURSO = 1L;
    private static final Long ID_CREDITO = 2L;
    private static final Long ID_CLIENTE = 3L;
    private static final String ESTADO_CUOTA =
            "PENDIENTE";

    @Mock
    private ContratoCreditoService contratoCreditoService;

    @Mock
    private CuotaService cuotaService;

    @Mock
    private DesembolsoService desembolsoService;

    @Mock
    private GarantiaService garantiaService;

    @Mock
    private HistorialCreditoService historialCreditoService;

    @Mock
    private PerfilClienteService perfilClienteService;

    @Mock
    private ProcesoAprobacionFacade procesoAprobacionFacade;

    @Mock
    private ReglaEvaluacionService reglaEvaluacionService;

    @Mock
    private TipoCreditoService tipoCreditoService;

    @Test
    void contratoController_delegaGeneracionYConsulta() {
        ContratoCreditoController controller =
                new ContratoCreditoController(
                        contratoCreditoService
                );

        ContratoCreditoRequest request =
                new ContratoCreditoRequest();

        ContratoCreditoResponse generado =
                new ContratoCreditoResponse();

        ContratoCreditoResponse consultado =
                new ContratoCreditoResponse();

        when(contratoCreditoService.generarContrato(
                ID_CREDITO,
                request
        )).thenReturn(generado);

        when(contratoCreditoService
                .obtenerContratoPorCredito(
                        ID_CREDITO
                ))
                .thenReturn(consultado);

        assertSame(
                generado,
                controller.generarContrato(
                        ID_CREDITO,
                        request
                )
        );

        assertSame(
                consultado,
                controller.obtenerContratoPorCredito(
                        ID_CREDITO
                )
        );
    }

    @Test
    void cuotaController_listaPorEstado() {
        CuotaController controller =
                new CuotaController(cuotaService);

        List<CuotaResponse> lista =
                List.of(new CuotaResponse());

        when(cuotaService.listarPorEstado(
                ESTADO_CUOTA
        )).thenReturn(lista);

        ResponseEntity<List<CuotaResponse>> response =
                controller.listarPorEstado(
                        ESTADO_CUOTA
                );

        assertSame(lista, response.getBody());
        assertEquals(
                HttpStatus.OK,
                response.getStatusCode()
        );
    }

    @Test
    void desembolsoController_delegaAmbasOperaciones() {
        DesembolsoController controller =
                new DesembolsoController(
                        desembolsoService
                );

        DesembolsoRequest request =
                new DesembolsoRequest();

        DesembolsoResponse registrado =
                new DesembolsoResponse();

        DesembolsoResponse consultado =
                new DesembolsoResponse();

        when(desembolsoService.registrarDesembolso(
                ID_CREDITO,
                request
        )).thenReturn(registrado);

        when(desembolsoService.obtenerPorCredito(
                ID_CREDITO
        )).thenReturn(consultado);

        assertSame(
                registrado,
                controller.registrarDesembolso(
                        ID_CREDITO,
                        request
                )
        );

        assertSame(
                consultado,
                controller.obtenerDesembolsoPorCredito(
                        ID_CREDITO
                )
        );
    }

    @Test
    void garantiaController_delegaTodasLasOperaciones() {
        GarantiaController controller =
                new GarantiaController(
                        garantiaService
                );

        GarantiaRequest request =
                new GarantiaRequest();

        GarantiaResponse response =
                new GarantiaResponse();

        List<GarantiaResponse> lista =
                List.of(response);

        when(garantiaService.registrarGarantia(
                request
        )).thenReturn(response);

        when(garantiaService.obtenerGarantiaPorId(
                ID_RECURSO
        )).thenReturn(response);

        when(garantiaService.listarGarantiasPorCredito(
                ID_CREDITO
        )).thenReturn(lista);

        when(garantiaService.actualizarValorGarantia(
                ID_RECURSO,
                30000.0
        )).thenReturn(response);

        when(garantiaService.liberarGarantia(
                ID_RECURSO
        )).thenReturn(response);

        assertEquals(
                HttpStatus.CREATED,
                controller.registrarGarantia(
                        request
                ).getStatusCode()
        );

        assertSame(
                response,
                controller.obtenerGarantia(
                        ID_RECURSO
                ).getBody()
        );

        assertSame(
                lista,
                controller.listarPorCredito(
                        ID_CREDITO
                ).getBody()
        );

        assertSame(
                response,
                controller.actualizarValor(
                        ID_RECURSO,
                        30000.0
                ).getBody()
        );

        assertSame(
                response,
                controller.liberarGarantia(
                        ID_RECURSO
                ).getBody()
        );
    }

    @Test
    void historialController_registraYConsulta() {
        HistorialCreditoController controller =
                new HistorialCreditoController(
                        historialCreditoService
                );

        HistorialCreditoRequest request =
                new HistorialCreditoRequest();

        HistorialCreditoResponse response =
                new HistorialCreditoResponse();

        List<HistorialCreditoResponse> lista =
                List.of(response);

        when(historialCreditoService.registrarConsulta(
                request
        )).thenReturn(response);

        when(historialCreditoService
                .obtenerUltimoPorCliente(
                        ID_CLIENTE
                ))
                .thenReturn(response);

        when(historialCreditoService.listarPorCliente(
                ID_CLIENTE
        )).thenReturn(lista);

        assertEquals(
                HttpStatus.CREATED,
                controller.registrarConsulta(
                        request
                ).getStatusCode()
        );

        assertSame(
                response,
                controller.obtenerUltimoPorCliente(
                        ID_CLIENTE
                ).getBody()
        );

        assertSame(
                lista,
                controller.listarPorCliente(
                        ID_CLIENTE
                ).getBody()
        );
    }

    @Test
    void perfilController_consultaPerfilIntegral() {
        PerfilClienteController controller =
                new PerfilClienteController(
                        perfilClienteService
                );

        PerfilCrediticioResponse perfil =
                new PerfilCrediticioResponse();

        when(perfilClienteService.obtenerPerfil(
                ID_CLIENTE
        )).thenReturn(perfil);

        assertSame(
                perfil,
                controller.obtenerPerfil(
                        ID_CLIENTE
                ).getBody()
        );
    }

    @Test
    void procesoController_retornaCreado() {
        ProcesoAprobacionController controller =
                new ProcesoAprobacionController(
                        procesoAprobacionFacade
                );

        SolicitudCreditoRequest request =
                new SolicitudCreditoRequest();

        ProcesoAprobacionResponse response =
                new ProcesoAprobacionResponse();

        when(procesoAprobacionFacade
                .procesarCreditoCompleto(request))
                .thenReturn(response);

        ResponseEntity<ProcesoAprobacionResponse> entity =
                controller.procesarCreditoCompleto(
                        request
                );

        assertEquals(
                HttpStatus.CREATED,
                entity.getStatusCode()
        );
        assertSame(response, entity.getBody());
    }

    @Test
    void reglaController_delegaCrudCompleto() {
        ReglaEvaluacionController controller =
                new ReglaEvaluacionController(
                        reglaEvaluacionService
                );

        ReglaEvaluacionRequest request =
                new ReglaEvaluacionRequest();

        ReglaEvaluacionResponse response =
                new ReglaEvaluacionResponse();

        List<ReglaEvaluacionResponse> lista =
                List.of(response);

        when(reglaEvaluacionService.crearRegla(
                request
        )).thenReturn(response);

        when(reglaEvaluacionService.obtenerReglaPorId(
                ID_RECURSO
        )).thenReturn(response);

        when(reglaEvaluacionService.listarReglas())
                .thenReturn(lista);

        when(reglaEvaluacionService
                .listarReglasPorTipoCredito(
                        ID_CREDITO
                ))
                .thenReturn(lista);

        when(reglaEvaluacionService.actualizarRegla(
                ID_RECURSO,
                request
        )).thenReturn(response);

        assertEquals(
                HttpStatus.CREATED,
                controller.crearRegla(
                        request
                ).getStatusCode()
        );

        assertSame(
                response,
                controller.obtenerRegla(
                        ID_RECURSO
                ).getBody()
        );

        assertSame(
                lista,
                controller.listarReglas().getBody()
        );

        assertSame(
                lista,
                controller.listarReglasPorTipo(
                        ID_CREDITO
                ).getBody()
        );

        assertSame(
                response,
                controller.actualizarRegla(
                        ID_RECURSO,
                        request
                ).getBody()
        );

        assertEquals(
                HttpStatus.NO_CONTENT,
                controller.eliminarRegla(
                        ID_RECURSO
                ).getStatusCode()
        );

        verify(reglaEvaluacionService)
                .eliminarRegla(ID_RECURSO);
    }

    @Test
    void tipoCreditoController_delegaOperaciones() {
        TipoCreditoController controller =
                new TipoCreditoController(
                        tipoCreditoService
                );

        TipoCreditoRequest request =
                new TipoCreditoRequest();

        TipoCreditoResponse response =
                new TipoCreditoResponse();

        List<TipoCreditoResponse> lista =
                List.of(response);

        when(tipoCreditoService.listarTiposCredito())
                .thenReturn(lista);

        when(tipoCreditoService
                .obtenerTipoCreditoPorId(
                        ID_RECURSO
                ))
                .thenReturn(response);

        when(tipoCreditoService.crearTipoCredito(
                request
        )).thenReturn(response);

        when(tipoCreditoService.actualizarTipoCredito(
                ID_RECURSO,
                request
        )).thenReturn(response);

        assertSame(
                lista,
                controller.listarTiposCredito()
                        .getBody()
        );

        assertSame(
                response,
                controller.obtenerTipoCreditoPorId(
                        ID_RECURSO
                ).getBody()
        );

        assertEquals(
                HttpStatus.CREATED,
                controller.crearTipoCredito(
                        request
                ).getStatusCode()
        );

        assertSame(
                response,
                controller.actualizarTipoCredito(
                        ID_RECURSO,
                        request
                ).getBody()
        );
    }
}
