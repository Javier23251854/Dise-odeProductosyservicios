package pe.edu.utp.microcreditos.model;

import pe.edu.utp.microcreditos.config.TimeConfig;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.model.enums.EstadoNotificacion;
import pe.edu.utp.microcreditos.model.enums.TipoNotificacion;

import java.time.LocalDate;

/**
 * Notificación de cobranza enviada al cliente.
 * Contiene tipo de notificación (RECORDATORIO, AVISO_VENCIMIENTO, AVISO_MORA, COBRANZA_PREJUDICIAL),
 * mensaje, estado (PENDIENTE, ENVIADA, FALLIDA), fecha de envío, y referencias al cliente y a la cuota.
 */
@Entity
@Table(name = "notificacion_cobranza")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class NotificacionCobranza {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_notificacion")
    private Long idNotificacion;

    @Column(name = "fecha_notificacion", nullable = false)
    private LocalDate fechaNotificacion;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_notificacion", nullable = false, length = 40)
    private TipoNotificacion tipoNotificacion;

    @Column(name = "mensaje", nullable = false, length = 300)
    private String mensaje;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_notificacion", nullable = false, length = 30)
    private EstadoNotificacion estadoNotificacion;

    @ManyToOne
    @JoinColumn(name = "id_cliente", nullable = false)
    private Cliente cliente;

    @ManyToOne
    @JoinColumn(name = "id_cuota", nullable = false)
    private Cuota cuota;

    /**
     * Marca la notificación como ENVIADA.
     * Valida que cliente, cuota, mensaje y tipo de notificación estén presentes.
     */
    public void marcarEnviada() {
        if (cliente == null || cuota == null) {
            throw new IllegalArgumentException(
                    "La notificación debe estar asociada a un cliente y una cuota");
        }
        if (mensaje == null || mensaje.isBlank()) {
            throw new IllegalArgumentException(
                    "El mensaje de la notificación es obligatorio");
        }
        if (tipoNotificacion == null) {
            throw new IllegalArgumentException(
                    "El tipo de notificación es obligatorio");
        }
        this.fechaNotificacion = LocalDate.now(TimeConfig.ZONA_NEGOCIO);
        this.estadoNotificacion = EstadoNotificacion.ENVIADA;
    }

    /**
     * Verifica si la notificación fue enviada exitosamente.
     *
     * @return true si el estado es ENVIADA
     */
    public boolean estaEnviada() {
        return EstadoNotificacion.ENVIADA.equals(this.estadoNotificacion);
    }
}