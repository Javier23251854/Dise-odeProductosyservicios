package pe.edu.utp.microcreditos.model;

import pe.edu.utp.microcreditos.config.TimeConfig;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.model.enums.EstadoCliente;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;

/**
 * Cliente del sistema de microcréditos.
 * Contiene información personal, DNI, direcciones, empleos, ingresos y referencias.
 * Es la entidad central para solicitudes de crédito.
 */
@Entity
@Table(name = "cliente")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Cliente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "idcliente")
    private Long idCliente;

    @Column(name = "codigocliente", nullable = false, unique = true, length = 20)
    private String codigoCliente;

    @Column(name = "nombres", nullable = false, length = 100)
    private String nombres;

    @Column(name = "apellidos", nullable = false, length = 100)
    private String apellidos;

    @Column(name = "fechanacimiento", nullable = false)
    private LocalDate fechaNacimiento;

    @Column(name = "telefono", nullable = false, unique = true, length = 20)
    private String telefono;

    @Column(name = "correo", nullable = false, unique = true, length = 120)
    private String correo;

    @Enumerated(EnumType.STRING)
    @Column(name = "estadocliente", nullable = false, length = 30)
    private EstadoCliente estadoCliente;

    @OneToOne(mappedBy = "cliente", cascade = CascadeType.ALL, orphanRemoval = true)
    private Dni dni;

    @OneToMany(mappedBy = "cliente", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SolicitudCredito> solicitudes = new ArrayList<>();

    @OneToMany(mappedBy = "cliente", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Direccion> direcciones = new ArrayList<>();

    @OneToMany(mappedBy = "cliente", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Empleo> empleos = new ArrayList<>();

    @OneToMany(mappedBy = "cliente", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Ingreso> ingresos = new ArrayList<>();

    @OneToMany(mappedBy = "cliente", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ReferenciaPersonal> referencias = new ArrayList<>();

    /**
     * Registra un nuevo cliente con los datos proporcionados.
     * Asigna estado ACTIVO por defecto y valida que sea mayor de edad.
     *
     * @param codigoCliente código único generado para el cliente
     * @param nombres nombres del cliente
     * @param apellidos apellidos del cliente
     * @param fechaNacimiento fecha de nacimiento
     * @param telefono número de teléfono
     * @param correo correo electrónico
     */
    public void registrar(String codigoCliente,
                          String nombres,
                          String apellidos,
                          LocalDate fechaNacimiento,
                          String telefono,
                          String correo) {
        validarDatosBasicos(nombres, apellidos, fechaNacimiento, telefono, correo);

        if (codigoCliente == null || codigoCliente.isBlank()) {
            throw new IllegalArgumentException("El código del cliente es obligatorio");
        }

        this.codigoCliente = codigoCliente;
        this.nombres = nombres.trim();
        this.apellidos = apellidos.trim();
        this.fechaNacimiento = fechaNacimiento;
        this.telefono = telefono.trim();
        this.correo = correo.trim().toLowerCase();
        this.estadoCliente = EstadoCliente.ACTIVO;
    }

    /**
     * Actualiza los datos del cliente.
     * Valida que los campos sean correctos.
     *
     * @param nombres nuevos nombres
     * @param apellidos nuevos apellidos
     * @param fechaNacimiento nueva fecha de nacimiento
     * @param telefono nuevo teléfono
     * @param correo nuevo correo
     */
    public void actualizarDatos(String nombres,
                                String apellidos,
                                LocalDate fechaNacimiento,
                                String telefono,
                                String correo) {
        validarDatosBasicos(nombres, apellidos, fechaNacimiento, telefono, correo);

        this.nombres = nombres.trim();
        this.apellidos = apellidos.trim();
        this.fechaNacimiento = fechaNacimiento;
        this.telefono = telefono.trim();
        this.correo = correo.trim().toLowerCase();
    }

    /**
     * Cambia el estado del cliente (ACTIVO, INACTIVO, BLOQUEADO).
     *
     * @param estadoCliente nuevo estado
     */
    public void cambiarEstado(EstadoCliente estadoCliente) {
        if (estadoCliente == null) {
            throw new IllegalArgumentException("El estado del cliente es obligatorio");
        }
        this.estadoCliente = estadoCliente;
    }

    /**
     * Devuelve el nombre completo (nombres + apellidos).
     *
     * @return nombre completo
     */
    public String getNombreCompleto() {
        return (nombres != null ? nombres.trim() : "") + " " + (apellidos != null ? apellidos.trim() : "");
    }

    /**
     * Calcula la edad actual del cliente basada en su fecha de nacimiento.
     *
     * @return edad en años
     */
    public int calcularEdad() {
        if (this.fechaNacimiento == null) {
            throw new IllegalStateException("La fecha de nacimiento del cliente no está registrada");
        }
        return Period.between(this.fechaNacimiento, LocalDate.now(TimeConfig.ZONA_NEGOCIO)).getYears();
    }

    /**
     * Verifica si el cliente está activo.
     *
     * @return true si está en estado ACTIVO
     */
    public boolean esActivo() {
        return EstadoCliente.ACTIVO.equals(this.estadoCliente);
    }

    /**
     * Verifica que el cliente tenga una edad mínima sin lanzar
     * excepciones cuando la fecha todavía no fue registrada.
     */
    public boolean tieneEdadMinima(Integer edadMinima) {
        return edadMinima != null
                && edadMinima >= 0
                && fechaNacimiento != null
                && calcularEdad() >= edadMinima;
    }

    /**
     * Asigna un DNI al cliente y establece la relación bidireccional.
     *
     * @param dni DNI a asignar
     */
    public void asignarDni(Dni dni) {
        if (dni == null) {
            throw new IllegalArgumentException("El DNI es obligatorio");
        }
        this.dni = dni;
        dni.setCliente(this);
    }

    private void validarDatosBasicos(String nombres,
                                     String apellidos,
                                     LocalDate fechaNacimiento,
                                     String telefono,
                                     String correo) {
        if (nombres == null || nombres.isBlank()) {
            throw new IllegalArgumentException("Los nombres son obligatorios");
        }
        if (apellidos == null || apellidos.isBlank()) {
            throw new IllegalArgumentException("Los apellidos son obligatorios");
        }
        if (fechaNacimiento == null || fechaNacimiento.isAfter(LocalDate.now(TimeConfig.ZONA_NEGOCIO))) {
            throw new IllegalArgumentException("La fecha de nacimiento no es válida");
        }
        if (calcularEdad(fechaNacimiento) < 18) {
            throw new IllegalArgumentException("El cliente debe ser mayor de edad");
        }
        if (telefono == null || telefono.isBlank()) {
            throw new IllegalArgumentException("El teléfono es obligatorio");
        }
        if (correo == null || correo.isBlank() || !correo.contains("@")) {
            throw new IllegalArgumentException("El correo no es válido");
        }
    }

    private int calcularEdad(LocalDate fechaNacimiento) {
        return Period.between(fechaNacimiento, LocalDate.now(TimeConfig.ZONA_NEGOCIO)).getYears();
    }

    /**
     * Agrega una dirección al cliente.
     *
     * @param direccion dirección a agregar
     */
    public void agregarDireccion(Direccion direccion) {
        direcciones.add(direccion);
        direccion.setCliente(this);
    }

    /**
     * Agrega un empleo al cliente.
     *
     * @param empleo empleo a agregar
     */
    public void agregarEmpleo(Empleo empleo) {
        empleos.add(empleo);
        empleo.setCliente(this);
    }

    /**
     * Agrega un ingreso al cliente.
     *
     * @param ingreso ingreso a agregar
     */
    public void agregarIngreso(Ingreso ingreso) {
        if (ingreso == null) {
            throw new IllegalArgumentException("El ingreso es obligatorio");
        }
        if (ingresos == null) {
            ingresos = new ArrayList<>();
        }
        if (!ingresos.contains(ingreso)) {
            ingresos.add(ingreso);
        }
        ingreso.setCliente(this);
    }

    /**
     * Agrega una referencia personal al cliente.
     *
     * @param referencia referencia a agregar
     */
    public void agregarReferencia(ReferenciaPersonal referencia) {
        referencias.add(referencia);
        referencia.setCliente(this);
    }

    /**
     * Calcula la suma de todos los ingresos mensuales del cliente.
     *
     * @return total de ingresos mensuales
     */
    public BigDecimal calcularIngresoTotalMensual() {
        return calcularIngresoTotalMensual(this.ingresos);
    }

    /**
     * Calcula el ingreso mensual usando una colección validada por la capa
     * de persistencia. Este método permite evaluar con información actual
     * sin alterar la relación administrada por JPA.
     *
     * @param ingresosEvaluados ingresos vigentes del cliente
     * @return suma monetaria de los ingresos válidos
     */
    public BigDecimal calcularIngresoTotalMensual(
            List<Ingreso> ingresosEvaluados) {

        if (ingresosEvaluados == null || ingresosEvaluados.isEmpty()) {
            return DecimalUtils.ZERO_MONEY;
        }

        BigDecimal total = ingresosEvaluados.stream()
                .filter(java.util.Objects::nonNull)
                .map(Ingreso::getMontoMensual)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return DecimalUtils.money(total);
    }
}