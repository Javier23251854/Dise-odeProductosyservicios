package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.Direccion;
import pe.edu.utp.microcreditos.model.Dni;
import pe.edu.utp.microcreditos.model.Empleo;
import pe.edu.utp.microcreditos.model.HistorialCredito;
import pe.edu.utp.microcreditos.model.Ingreso;
import pe.edu.utp.microcreditos.model.ReferenciaPersonal;
import pe.edu.utp.microcreditos.record.PerfilCrediticioResponse;
import pe.edu.utp.microcreditos.repository.ClienteRepository;
import pe.edu.utp.microcreditos.repository.DireccionRepository;
import pe.edu.utp.microcreditos.repository.EmpleoRepository;
import pe.edu.utp.microcreditos.repository.HistorialCreditoRepository;
import pe.edu.utp.microcreditos.repository.IngresoRepository;
import pe.edu.utp.microcreditos.repository.ReferenciaPersonalRepository;
import pe.edu.utp.microcreditos.service.PerfilClienteService;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PerfilClienteServiceImpl
        implements PerfilClienteService {

    private static final int EDAD_MINIMA = 18;
    private static final int ANTIGUEDAD_MINIMA = 6;
    private static final int MESES_HISTORIAL = 6;
    private static final int TOTAL_REQUISITOS = 8;

    private final ClienteRepository clienteRepository;
    private final DireccionRepository direccionRepository;
    private final EmpleoRepository empleoRepository;
    private final IngresoRepository ingresoRepository;
    private final ReferenciaPersonalRepository
            referenciaPersonalRepository;
    private final HistorialCreditoRepository
            historialCreditoRepository;

    @Override
    @Transactional(readOnly = true)
    public PerfilCrediticioResponse obtenerPerfil(
            Long idCliente) {

        if (idCliente == null) {
            throw new ReglaNegocioException(
                    "El identificador del cliente "
                            + "es obligatorio"
            );
        }

        Cliente cliente = clienteRepository
                .findById(idCliente)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                "Cliente",
                                idCliente
                        )
                );

        return construirPerfil(cliente);
    }

    @Override
    @Transactional(readOnly = true)
    public PerfilCrediticioResponse validarParaEvaluacion(
            Cliente cliente) {

        if (cliente == null
                || cliente.getIdCliente() == null) {

            throw new ReglaNegocioException(
                    "La solicitud no tiene un cliente "
                            + "válido asociado"
            );
        }

        PerfilCrediticioResponse perfil =
                construirPerfil(cliente);

        if (!perfil.isAptoParaEvaluacion()) {
            throw new ReglaNegocioException(
                    "El perfil del cliente no está "
                            + "completo para la evaluación: "
                            + String.join(
                            "; ",
                            perfil.getObservaciones()
                    )
            );
        }

        return perfil;
    }

    private PerfilCrediticioResponse construirPerfil(
            Cliente cliente) {

        List<Direccion> direcciones =
                direccionRepository.findByCliente(
                        cliente
                );

        List<Empleo> empleos =
                empleoRepository.findByCliente(
                        cliente
                );

        List<Ingreso> ingresos =
                ingresoRepository.findByCliente(
                        cliente
                );

        List<ReferenciaPersonal> referencias =
                referenciaPersonalRepository
                        .findByCliente(cliente);

        HistorialCredito historial =
                historialCreditoRepository
                        .findTopByClienteOrderByFechaConsultaDesc(
                                cliente
                        )
                        .orElse(null);

        int direccionesValidas = contarDirecciones(
                direcciones
        );

        int empleosValidos = contarEmpleos(
                empleos
        );

        int ingresosValidos = contarIngresos(
                ingresos
        );

        int referenciasValidas = contarReferencias(
                referencias
        );

        BigDecimal ingresoTotal =
                cliente.calcularIngresoTotalMensual(
                        ingresos.stream()
                                .filter(
                                        Ingreso::
                                                esValidoParaEvaluacion
                                )
                                .toList()
                );

        Dni dni = cliente.getDni();

        boolean clienteActivo =
                cliente.esActivo();

        boolean mayorDeEdad =
                cliente.tieneEdadMinima(
                        EDAD_MINIMA
                );

        boolean dniRegistrado = dni != null;

        boolean dniValido = dniRegistrado
                && dni.numeroValido();

        boolean dniVigente = dniRegistrado
                && dni.esVigente();

        boolean dniAptoParaEvaluacion =
                dniRegistrado
                        && dni.esAptoParaEvaluacion();

        boolean historialRegistrado =
                historial != null;

        boolean historialReciente =
                historialRegistrado
                        && historial.consultaReciente(
                        MESES_HISTORIAL
                );

        boolean historialRiesgoAlto =
                historialRegistrado
                        && historial.esRiesgoAlto();

        int requisitosCumplidos = 0;

        requisitosCumplidos +=
                clienteActivo ? 1 : 0;
        requisitosCumplidos +=
                mayorDeEdad ? 1 : 0;
        requisitosCumplidos +=
                dniAptoParaEvaluacion ? 1 : 0;
        requisitosCumplidos +=
                direccionesValidas > 0 ? 1 : 0;
        requisitosCumplidos +=
                empleosValidos > 0 ? 1 : 0;
        requisitosCumplidos +=
                ingresosValidos > 0
                        && DecimalUtils.isPositive(
                        ingresoTotal
                )
                        ? 1
                        : 0;
        requisitosCumplidos +=
                referenciasValidas > 0 ? 1 : 0;
        requisitosCumplidos +=
                historialRegistrado
                        && historialReciente
                        ? 1
                        : 0;

        int porcentaje = Math.round(
                requisitosCumplidos
                        * 100.0F
                        / TOTAL_REQUISITOS
        );

        PerfilCrediticioResponse response =
                new PerfilCrediticioResponse();

        response.setIdCliente(
                cliente.getIdCliente()
        );
        response.setCodigoCliente(
                cliente.getCodigoCliente()
        );
        response.setNombreCliente(
                cliente.getNombreCompleto()
        );
        response.setClienteActivo(clienteActivo);
        response.setMayorDeEdad(mayorDeEdad);
        response.setDniRegistrado(dniRegistrado);
        response.setDniValido(dniValido);
        response.setDniVigente(dniVigente);
        response.setDniAptoParaEvaluacion(
                dniAptoParaEvaluacion
        );
        response.setDireccionesValidas(
                direccionesValidas
        );
        response.setEmpleosValidos(
                empleosValidos
        );
        response.setIngresosValidos(
                ingresosValidos
        );
        response.setReferenciasValidas(
                referenciasValidas
        );
        response.setIngresoTotalMensual(
                DecimalUtils.toDouble(
                        ingresoTotal
                )
        );
        response.setHistorialRegistrado(
                historialRegistrado
        );
        response.setHistorialReciente(
                historialReciente
        );
        response.setHistorialRiesgoAlto(
                historialRiesgoAlto
        );
        response.setPorcentajeCompletitud(
                porcentaje
        );

        /*
         * El propio DTO concentra el estado calculado del perfil.
         * De esta forma, la construcción de observaciones recibe
         * un solo objeto y no once parámetros independientes.
         */
        List<String> observaciones =
                construirObservaciones(response);

        response.setAptoParaEvaluacion(
                observaciones.isEmpty()
        );
        response.setObservaciones(
                observaciones
        );

        return response;
    }

    private int contarDirecciones(
            List<Direccion> direcciones) {

        if (direcciones == null) {
            return 0;
        }

        return Math.toIntExact(
                direcciones.stream()
                        .filter(Direccion::esCompleta)
                        .count()
        );
    }

    private int contarEmpleos(
            List<Empleo> empleos) {

        if (empleos == null) {
            return 0;
        }

        return Math.toIntExact(
                empleos.stream()
                        .filter(empleo ->
                                empleo.esValidoParaEvaluacion(
                                        ANTIGUEDAD_MINIMA
                                )
                        )
                        .count()
        );
    }

    private int contarIngresos(
            List<Ingreso> ingresos) {

        if (ingresos == null) {
            return 0;
        }

        return Math.toIntExact(
                ingresos.stream()
                        .filter(
                                Ingreso::
                                        esValidoParaEvaluacion
                        )
                        .count()
        );
    }

    private int contarReferencias(
            List<ReferenciaPersonal> referencias) {

        if (referencias == null) {
            return 0;
        }

        return Math.toIntExact(
                referencias.stream()
                        .filter(
                                ReferenciaPersonal::
                                        esValida
                        )
                        .count()
        );
    }

    private List<String> construirObservaciones(
            PerfilCrediticioResponse perfil) {

        List<String> observaciones =
                new ArrayList<>();

        if (!perfil.isClienteActivo()) {
            observaciones.add(
                    "el cliente no está activo"
            );
        }

        if (!perfil.isMayorDeEdad()) {
            observaciones.add(
                    "no cumple la edad mínima"
            );
        }

        if (!perfil.isDniRegistrado()) {
            observaciones.add(
                    "no tiene DNI registrado"
            );
        } else {
            if (!perfil.isDniValido()) {
                observaciones.add(
                        "el número de DNI no es válido"
                );
            }

            if (!perfil.isDniVigente()) {
                observaciones.add(
                        "el DNI está vencido"
                );
            }
        }

        if (perfil.getDireccionesValidas() == 0) {
            observaciones.add(
                    "no tiene una dirección válida"
            );
        }

        if (perfil.getEmpleosValidos() == 0) {
            observaciones.add(
                    "no tiene empleo válido con seis "
                            + "meses de antigüedad"
            );
        }

        if (perfil.getIngresosValidos() == 0) {
            observaciones.add(
                    "no tiene ingresos válidos"
            );
        }

        if (perfil.getReferenciasValidas() == 0) {
            observaciones.add(
                    "no tiene una referencia personal válida"
            );
        }

        if (!perfil.isHistorialRegistrado()) {
            observaciones.add(
                    "no tiene historial crediticio registrado"
            );
        } else if (!perfil.isHistorialReciente()) {
            observaciones.add(
                    "el historial crediticio tiene "
                            + "más de seis meses"
            );
        }

        return observaciones;
    }

}
