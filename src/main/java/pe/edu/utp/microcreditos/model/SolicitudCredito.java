package pe.edu.utp.microcreditos.model;

import pe.edu.utp.microcreditos.config.TimeConfig;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.model.enums.EstadoSolicitud;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "solicitudcredito")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SolicitudCredito {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "idsolicitud")
    private Long idSolicitud;


    /**
     * Versión utilizada por JPA para detectar actualizaciones concurrentes.
     * No debe modificarse manualmente.
     */
    @Version
    @Column(name = "version_registro", nullable = false)
    private Long version;
    @Column(name = "fechasolicitud", nullable = false)
    private LocalDate fechaSolicitud;

    @Column(name = "montosolicitado", nullable = false, precision = 15, scale = 2)
    private BigDecimal montoSolicitado;

    @Column(name = "plazomeses", nullable = false)
    private Integer plazoMeses;

    @Column(name = "motivo", nullable = false, length = 200)
    private String motivo;

    @Enumerated(EnumType.STRING)
    @Column(name = "estadosolicitud", nullable = false, length = 30)
    private EstadoSolicitud estadoSolicitud;

    @ManyToOne
    @JoinColumn(name = "idcliente", nullable = false)
    private Cliente cliente;

    @ManyToOne
    @JoinColumn(name = "idtipocredito", nullable = false)
    private TipoCredito tipoCredito;

    @ManyToOne
    @JoinColumn(name = "idsede", nullable = false)
    private Sede sede;

    public void setMontoSolicitado(BigDecimal montoSolicitado) {
        this.montoSolicitado = DecimalUtils.money(montoSolicitado);
    }

    public void setMontoSolicitado(Double montoSolicitado) {
        this.montoSolicitado = DecimalUtils.money(montoSolicitado);
    }

    public void registrar() {
        if (montoSolicitado == null || montoSolicitado.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El monto solicitado debe ser mayor a cero");
        }
        if (plazoMeses == null || plazoMeses <= 0) {
            throw new IllegalArgumentException("El plazo en meses debe ser mayor a cero");
        }
        if (motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException("El motivo es obligatorio");
        }
        if (cliente == null) {
            throw new IllegalArgumentException("El cliente es obligatorio");
        }
        if (tipoCredito == null) {
            throw new IllegalArgumentException("El tipo de crédito es obligatorio");
        }
        if (sede == null) {
            throw new IllegalArgumentException("La sede es obligatoria");
        }
        if (!tipoCredito.permiteMonto(montoSolicitado)) {
            throw new IllegalArgumentException("El monto solicitado no está permitido para el tipo de crédito");
        }
        if (!tipoCredito.permitePlazo(plazoMeses)) {
            throw new IllegalArgumentException("El plazo solicitado no está permitido para el tipo de crédito");
        }

        this.fechaSolicitud = LocalDate.now(TimeConfig.ZONA_NEGOCIO);
        this.estadoSolicitud = EstadoSolicitud.PENDIENTE;
    }

    public void cambiarEstado(EstadoSolicitud estadoSolicitud) {
        if (estadoSolicitud == null) {
            throw new IllegalArgumentException("El estado de la solicitud es obligatorio");
        }
        this.estadoSolicitud = estadoSolicitud;
    }

    public boolean esPendiente() {
        return EstadoSolicitud.PENDIENTE.equals(this.estadoSolicitud);
    }

    public boolean estaAprobada() {
        return EstadoSolicitud.APROBADA.equals(this.estadoSolicitud);
    }

    public boolean estaRechazada() {
        return EstadoSolicitud.RECHAZADA.equals(this.estadoSolicitud);
    }
}
