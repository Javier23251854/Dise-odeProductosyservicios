package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import pe.edu.utp.microcreditos.exception.EstadoInvalidoException;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.Dni;
import pe.edu.utp.microcreditos.model.enums.EstadoCliente;
import pe.edu.utp.microcreditos.record.ClienteRequest;
import pe.edu.utp.microcreditos.record.ClienteResponse;
import pe.edu.utp.microcreditos.record.DniRequest;
import pe.edu.utp.microcreditos.record.DniResponse;
import pe.edu.utp.microcreditos.repository.ClienteRepository;
import pe.edu.utp.microcreditos.repository.DniRepository;
import pe.edu.utp.microcreditos.service.ClienteService;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ClienteServiceImpl implements ClienteService {

    private final ClienteRepository clienteRepository;
    private final DniRepository dniRepository;

    @Override
    public ClienteResponse registrarCliente(ClienteRequest request) {
        String correo = request.getCorreo().trim().toLowerCase();
        String telefono = request.getTelefono().trim();

        if (clienteRepository.findByCorreo(correo).isPresent()) {
            throw new ReglaNegocioException("Ya existe un cliente registrado con el correo: " + request.getCorreo());
        }

        if (clienteRepository.findByTelefono(telefono).isPresent()) {
            throw new ReglaNegocioException("Ya existe un cliente registrado con el teléfono: " + request.getTelefono());
        }

        if (request.getNumeroDni() != null && !request.getNumeroDni().isBlank()
                && dniRepository.findByNumeroDni(request.getNumeroDni().trim()).isPresent()) {
            throw new ReglaNegocioException("Ya existe un cliente registrado con el DNI: " + request.getNumeroDni());
        }

        Cliente cliente = new Cliente();
        cliente.registrar(
                generarCodigoCliente(),
                request.getNombres(),
                request.getApellidos(),
                request.getFechaNacimiento(),
                request.getTelefono(),
                request.getCorreo()
        );

        if (request.getNumeroDni() != null && !request.getNumeroDni().isBlank()) {
            Dni dni = new Dni();
            try {
                // CORRECCIÓN: Usamos el método nativo del modelo
                dni.registrar(request.getNumeroDni().trim());
            } catch (IllegalArgumentException ex) {
                throw new ReglaNegocioException(ex.getMessage());
            }
            cliente.asignarDni(dni);
        }

        return mapToResponse(clienteRepository.save(cliente));
    }

    @Override
    public ClienteResponse obtenerClientePorId(Long id) {
        return mapToResponse(obtenerClienteEntityPorId(id));
    }

    @Override
    public ClienteResponse buscarPorCodigo(String codigoCliente) {
        return mapToResponse(
                clienteRepository.findByCodigoCliente(codigoCliente)
                        .orElseThrow(() -> new RecursoNoEncontradoException("Cliente", "codigoCliente", codigoCliente)));
    }

    @Override
    public Cliente obtenerClienteEntityPorId(Long id) {
        return clienteRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Cliente", id));
    }

    @Override
    public ClienteResponse actualizarCliente(Long id, ClienteRequest request) {
        Cliente cliente = obtenerClienteEntityPorId(id);
        String correo = request.getCorreo().trim().toLowerCase();
        String telefono = request.getTelefono().trim();

        clienteRepository.findByCorreo(correo)
                .filter(c -> !c.getIdCliente().equals(id))
                .ifPresent(c -> {
                    throw new ReglaNegocioException("El correo ya está registrado en otro cliente: " + request.getCorreo());
                });

        clienteRepository.findByTelefono(telefono)
                .filter(c -> !c.getIdCliente().equals(id))
                .ifPresent(c -> {
                    throw new ReglaNegocioException("El teléfono ya está registrado en otro cliente: " + request.getTelefono());
                });

        cliente.actualizarDatos(
                request.getNombres(),
                request.getApellidos(),
                request.getFechaNacimiento(),
                request.getTelefono(),
                request.getCorreo()
        );

        return mapToResponse(clienteRepository.save(cliente));
    }

    @Override
    public ClienteResponse cambiarEstadoCliente(Long id, String estado) {
        Cliente cliente = obtenerClienteEntityPorId(id);
        EstadoCliente nuevoEstado;
        try {
            nuevoEstado = EstadoCliente.valueOf(estado.toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new EstadoInvalidoException("EstadoCliente", estado);
        }

        cliente.cambiarEstado(nuevoEstado);
        return mapToResponse(clienteRepository.save(cliente));
    }

    @Override
    public DniResponse asignarDni(Long idCliente, DniRequest request) {
        Cliente cliente = obtenerClienteEntityPorId(idCliente);
        if (!cliente.esActivo()) {
            throw new ReglaNegocioException("No se puede asignar DNI a un cliente inactivo");
        }

        if (cliente.calcularEdad() < 18) {
            throw new ReglaNegocioException("Solo se puede asignar DNI a clientes mayores de edad");
        }

        String numeroDni = request.getNumeroDni().trim();
        dniRepository.findByNumeroDni(numeroDni)
                .filter(dniExistente -> cliente.getDni() == null
                        || !dniExistente.getIdDni().equals(cliente.getDni().getIdDni()))
                .ifPresent(dniExistente -> {
                    throw new ReglaNegocioException("El número de DNI ya está registrado");
                });

        Dni dni = cliente.getDni() != null ? cliente.getDni() : new Dni();

        try {
            // CORRECCIÓN: Usamos el validador del modelo
            dni.registrar(numeroDni);
        } catch (IllegalArgumentException ex) {
            throw new ReglaNegocioException(ex.getMessage());
        }

        dni.actualizarFechas(request.getFechaEmision(), request.getFechaCaducidad());
        cliente.asignarDni(dni);

        clienteRepository.save(cliente);
        return mapToDniResponse(cliente.getDni());
    }

    @Override
    public DniResponse obtenerDniPorCliente(Long idCliente) {
        Cliente cliente = obtenerClienteEntityPorId(idCliente);
        if (cliente.getDni() == null) {
            throw new RecursoNoEncontradoException("Dni", "idCliente", String.valueOf(idCliente));
        }

        return mapToDniResponse(cliente.getDni());
    }

    private ClienteResponse mapToResponse(Cliente cliente) {
        ClienteResponse response = new ClienteResponse();
        response.setIdCliente(cliente.getIdCliente());
        response.setCodigoCliente(cliente.getCodigoCliente());
        response.setNombresCompletos(cliente.getNombreCompleto());
        response.setTelefono(cliente.getTelefono());
        response.setCorreo(cliente.getCorreo());
        response.setEstadoCliente(cliente.getEstadoCliente().name());
        return response;
    }

    private DniResponse mapToDniResponse(Dni dni) {
        DniResponse response = new DniResponse();
        response.setIdDni(dni.getIdDni());
        response.setNumeroDni(dni.getNumeroDni());
        response.setFechaEmision(dni.getFechaEmision());
        response.setFechaCaducidad(dni.getFechaCaducidad());
        response.setVigente(dni.esVigente());
        response.setIdCliente(dni.getCliente().getIdCliente());
        response.setNombreCliente(dni.getCliente().getNombreCompleto());
        return response;
    }

    private String generarCodigoCliente() {
        return "CLI-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}