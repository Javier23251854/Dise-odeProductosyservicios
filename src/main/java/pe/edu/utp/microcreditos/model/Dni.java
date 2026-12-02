package pe.edu.utp.microcreditos.model;

import pe.edu.utp.microcreditos.config.TimeConfig;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/**
 * Documento Nacional de Identidad del cliente.
 * Contiene el número de DNI, fechas de emisión y caducidad, y la referencia al cliente.
 * Permite validar el número y la vigencia del documento.
 */
@Entity
@Table(name = "dni")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Dni {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "iddni")
    private Long idDni;

    @Column(name = "numerodni", nullable = false, unique = true, length = 8)
    private String numeroDni;

    @Column(name = "fechaemision")
    private LocalDate fechaEmision;

    @Column(name = "fechacaducidad")
    private LocalDate fechaCaducidad;

    @OneToOne
    @JoinColumn(name = "idcliente", nullable = false, unique = true)
    private Cliente cliente;

    /**
     * Registra el número de DNI validando que tenga 8 dígitos.
     *
     * @param numeroDni número de DNI
     */
    public void registrar(String numeroDni) {
        if (numeroDni == null || !numeroDni.matches("\\d{8}")) {
            throw new IllegalArgumentException("El número de DNI debe tener 8 dígitos");
        }
        this.numeroDni = numeroDni;
    }

    /**
     * Verifica si el DNI está vigente (fecha de caducidad no pasada o nula).
     *
     * @return true si la fecha de caducidad es nula o futura
     */
    public boolean esVigente() {
        return fechaCaducidad == null || !fechaCaducidad.isBefore(LocalDate.now(TimeConfig.ZONA_NEGOCIO));
    }

    /**
     * Valida que el número de DNI tenga exactamente 8 dígitos.
     *
     * @return true si el número cumple el formato
     */
    public boolean numeroValido() {
        return numeroDni != null
                && numeroDni.matches("\\d{8}");
    }

    /**
     * Un DNI es apto cuando su número es válido y el documento
     * permanece vigente.
     */
    public boolean esAptoParaEvaluacion() {
        return numeroValido() && esVigente();
    }

    /**
     * Actualiza las fechas de emisión y caducidad.
     * Valida que la fecha de caducidad no sea anterior a la de emisión.
     *
     * @param fechaEmision nueva fecha de emisión
     * @param fechaCaducidad nueva fecha de caducidad
     */
    public void actualizarFechas(LocalDate fechaEmision, LocalDate fechaCaducidad) {
        if (fechaEmision != null && fechaCaducidad != null && fechaCaducidad.isBefore(fechaEmision)) {
            throw new IllegalArgumentException("La fecha de caducidad no puede ser menor que la fecha de emisión");
        }
        this.fechaEmision = fechaEmision;
        this.fechaCaducidad = fechaCaducidad;
    }
}