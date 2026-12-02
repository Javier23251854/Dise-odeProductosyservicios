package pe.edu.utp.microcreditos.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Dirección física de un cliente.
 * Contiene departamento, provincia, distrito, dirección detallada y referencia.
 * Está asociada a un cliente.
 */
@Entity
@Table(name = "direccion")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Direccion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_direccion")
    private Long idDireccion;

    @Column(name = "departamento", nullable = false, length = 60)
    private String departamento;

    @Column(name = "provincia", nullable = false, length = 60)
    private String provincia;

    @Column(name = "distrito", nullable = false, length = 60)
    private String distrito;

    @Column(name = "direccion_detalle", nullable = false, length = 200)
    private String direccionDetalle;

    @Column(name = "referencia", length = 200)
    private String referencia;

    @ManyToOne
    @JoinColumn(name = "id_cliente", nullable = false)
    private Cliente cliente;

    /**
     * Actualiza los datos de la dirección.
     * Valida que todos los campos obligatorios estén completos.
     *
     * @param departamento nuevo departamento
     * @param provincia nueva provincia
     * @param distrito nuevo distrito
     * @param direccionDetalle nueva dirección detallada
     * @param referencia nueva referencia (opcional)
     */
    public void actualizarDireccion(String departamento, String provincia, String distrito,
                                    String direccionDetalle, String referencia) {
        if (departamento == null || departamento.isBlank()) {
            throw new IllegalArgumentException("El departamento es obligatorio");
        }
        if (provincia == null || provincia.isBlank()) {
            throw new IllegalArgumentException("La provincia es obligatoria");
        }
        if (distrito == null || distrito.isBlank()) {
            throw new IllegalArgumentException("El distrito es obligatorio");
        }
        if (direccionDetalle == null || direccionDetalle.isBlank()) {
            throw new IllegalArgumentException("La dirección detallada es obligatoria");
        }

        this.departamento = departamento;
        this.provincia = provincia;
        this.distrito = distrito;
        this.direccionDetalle = direccionDetalle;
        this.referencia = referencia;
    }

    /**
     * Indica si la dirección contiene los datos mínimos para ubicar
     * al cliente durante la evaluación y la cobranza.
     */
    public boolean esCompleta() {
        return departamento != null
                && !departamento.isBlank()
                && provincia != null
                && !provincia.isBlank()
                && distrito != null
                && !distrito.isBlank()
                && direccionDetalle != null
                && !direccionDetalle.isBlank();
    }

}
