package pe.edu.utp.microcreditos.TestMicrocreditos;

import pe.edu.utp.microcreditos.config.TimeConfig;

import java.time.Month;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.Credito;
import pe.edu.utp.microcreditos.model.Sede;
import pe.edu.utp.microcreditos.model.SolicitudCredito;
import pe.edu.utp.microcreditos.model.TipoCredito;
import pe.edu.utp.microcreditos.model.enums.EstadoCliente;
import pe.edu.utp.microcreditos.model.enums.EstadoCredito;
import pe.edu.utp.microcreditos.model.enums.EstadoSede;
import pe.edu.utp.microcreditos.model.enums.EstadoSolicitud;
import pe.edu.utp.microcreditos.repository.ClienteRepository;
import pe.edu.utp.microcreditos.repository.CreditoRepository;
import pe.edu.utp.microcreditos.repository.SedeRepository;
import pe.edu.utp.microcreditos.repository.SolicitudCreditoRepository;
import pe.edu.utp.microcreditos.repository.TipoCreditoRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class OptimisticLockIntegrationTest {

    @Autowired
    private CreditoRepository creditoRepository;

    @Autowired
    private SolicitudCreditoRepository solicitudCreditoRepository;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private TipoCreditoRepository tipoCreditoRepository;

    @Autowired
    private SedeRepository sedeRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate transactionTemplate;

    private Long idCredito;
    private Long idSolicitud;
    private Long idCliente;
    private Long idTipoCredito;
    private Long idSede;

    @BeforeEach
    void setUp() {
        transactionTemplate = new TransactionTemplate(transactionManager);
        idCredito = transactionTemplate.execute(status -> crearCreditoDePrueba());
    }

    @AfterEach
    void limpiarDatos() {
        transactionTemplate.executeWithoutResult(status -> {
            if (idCredito != null && creditoRepository.existsById(idCredito)) {
                creditoRepository.deleteById(idCredito);
            }
            if (idSolicitud != null
                    && solicitudCreditoRepository.existsById(idSolicitud)) {
                solicitudCreditoRepository.deleteById(idSolicitud);
            }
            if (idCliente != null && clienteRepository.existsById(idCliente)) {
                clienteRepository.deleteById(idCliente);
            }
            if (idTipoCredito != null
                    && tipoCreditoRepository.existsById(idTipoCredito)) {
                tipoCreditoRepository.deleteById(idTipoCredito);
            }
            if (idSede != null && sedeRepository.existsById(idSede)) {
                sedeRepository.deleteById(idSede);
            }
        });
    }

    @Test
    void rechazaActualizacionConVersionDesactualizada() {
        Credito lecturaAntigua = transactionTemplate.execute(
                status -> creditoRepository.findById(idCredito).orElseThrow()
        );

        assertNotNull(lecturaAntigua);
        assertNotNull(lecturaAntigua.getVersion());

        Long versionInicial = lecturaAntigua.getVersion();

        transactionTemplate.executeWithoutResult(status -> {
            Credito creditoActual = creditoRepository
                    .findById(idCredito)
                    .orElseThrow();

            creditoActual.actualizarSaldo(new BigDecimal("900.00"));
            creditoRepository.saveAndFlush(creditoActual);
        });

        assertThrows(
                OptimisticLockingFailureException.class,
                () -> transactionTemplate.executeWithoutResult(status -> {
                    lecturaAntigua.actualizarSaldo(
                            new BigDecimal("800.00")
                    );
                    creditoRepository.saveAndFlush(lecturaAntigua);
                })
        );

        Credito creditoFinal = transactionTemplate.execute(
                status -> creditoRepository.findById(idCredito).orElseThrow()
        );

        assertNotNull(creditoFinal);
        assertEquals(
                0,
                creditoFinal.getSaldoCapital()
                        .compareTo(new BigDecimal("900.00"))
        );
        assertTrue(
                creditoFinal.getVersion() > versionInicial,
                "La versión debe incrementarse después de actualizar"
        );
    }

    private Long crearCreditoDePrueba() {
        String sufijo = UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 10);

        Cliente cliente = new Cliente();
        cliente.setCodigoCliente("CLI-" + sufijo);
        cliente.setNombres("Cliente");
        cliente.setApellidos("Concurrente");
        cliente.setFechaNacimiento(LocalDate.of(1990, Month.JANUARY, 1));
        cliente.setTelefono("9" + sufijo.substring(0, 8));
        cliente.setCorreo("cliente." + sufijo + "@test.com");
        cliente.setEstadoCliente(EstadoCliente.ACTIVO);
        cliente = clienteRepository.saveAndFlush(cliente);
        idCliente = cliente.getIdCliente();

        TipoCredito tipoCredito = new TipoCredito();
        tipoCredito.setNombre("TIPO-" + sufijo);
        tipoCredito.setDescripcion("Tipo para prueba de concurrencia");
        tipoCredito.setMontoMinimo(new BigDecimal("100.00"));
        tipoCredito.setMontoMaximo(new BigDecimal("10000.00"));
        tipoCredito.setTasaInteresBase(10.0);
        tipoCredito.setPlazoMinimoMeses(1);
        tipoCredito.setPlazoMaximoMeses(24);
        tipoCredito = tipoCreditoRepository.saveAndFlush(tipoCredito);
        idTipoCredito = tipoCredito.getIdTipoCredito();

        Sede sede = new Sede();
        sede.setNombre("SEDE-" + sufijo);
        sede.setDireccion("Dirección de prueba");
        sede.setTelefono("8" + sufijo.substring(0, 8));
        sede.setDistrito("Lima");
        sede.setEstadoSede(EstadoSede.ACTIVA);
        sede = sedeRepository.saveAndFlush(sede);
        idSede = sede.getIdSede();

        SolicitudCredito solicitud = new SolicitudCredito();
        solicitud.setFechaSolicitud(LocalDate.now(TimeConfig.ZONA_NEGOCIO));
        solicitud.setMontoSolicitado(new BigDecimal("1000.00"));
        solicitud.setPlazoMeses(12);
        solicitud.setMotivo("Prueba de concurrencia");
        solicitud.setEstadoSolicitud(EstadoSolicitud.APROBADA);
        solicitud.setCliente(cliente);
        solicitud.setTipoCredito(tipoCredito);
        solicitud.setSede(sede);
        solicitud = solicitudCreditoRepository.saveAndFlush(solicitud);
        idSolicitud = solicitud.getIdSolicitud();

        Credito credito = new Credito();
        credito.setNumeroCredito("CRE-LOCK-" + sufijo);
        credito.setFechaAprobacion(LocalDate.now(TimeConfig.ZONA_NEGOCIO));
        credito.setMontoAprobado(new BigDecimal("1000.00"));
        credito.setTasaInteres(10.0);
        credito.setPlazoMeses(12);
        credito.setEstadoCredito(EstadoCredito.APROBADO);
        credito.setSaldoCapital(new BigDecimal("1000.00"));
        credito.setSolicitudCredito(solicitud);

        credito = creditoRepository.saveAndFlush(credito);

        assertNotNull(
                credito.getVersion(),
                "Hibernate debe inicializar la versión al insertar"
        );

        return credito.getIdCredito();
    }
}
