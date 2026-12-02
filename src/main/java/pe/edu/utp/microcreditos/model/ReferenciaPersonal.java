package pe.edu.utp.microcreditos.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Referencia personal de un cliente (ej. familiar o amigo).
 * Contiene nombres, apellidos, parentesco, teléfono y referencia al cliente.
 */
@Entity
@Table(name = "referencia_personal")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ReferenciaPersonal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_referencia")
    private Long idReferencia;

    @Column(name = "nombres", nullable = false, length = 100)
    private String nombres;

    @Column(name = "apellidos", nullable = false, length = 100)
    private String apellidos;

    @Column(name = "parentesco", nullable = false, length = 50)
    private String parentesco;

    @Column(name = "telefono", nullable = false, length = 20)
    private String telefono;

    @ManyToOne
    @JoinColumn(name = "id_cliente", nullable = false)
    private Cliente cliente;

    /**
     * Actualiza los datos de la referencia personal.
     * Valida que todos los campos obligatorios estén completos.
     *
     * @param nombres nuevos nombres
     * @param apellidos nuevos apellidos
     * @param parentesco nuevo parentesco
     * @param telefono nuevo teléfono
     */
    public void actualizarReferencia(String nombres, String apellidos, String parentesco, String telefono) {
        if (nombres == null || nombres.isBlank()) {
            throw new IllegalArgumentException("Los nombres de la referencia son obligatorios");
        }
        if (apellidos == null || apellidos.isBlank()) {
            throw new IllegalArgumentException("Los apellidos de la referencia son obligatorios");
        }
        if (parentesco == null || parentesco.isBlank()) {
            throw new IllegalArgumentException("El parentesco de la referencia es obligatorio");
        }
        if (telefono == null || telefono.isBlank()) {
            throw new IllegalArgumentException("El teléfono de la referencia es obligatorio");
        }

        this.nombres = nombres;
        this.apellidos = apellidos;
        this.parentesco = parentesco;
        this.telefono = telefono;
    }

    /**
     * Verifica que la referencia tenga identidad, parentesco y un
     * teléfono peruano de nueve dígitos.
     */
    public boolean esValida() {
        return nombres != null
                && !nombres.isBlank()
                && apellidos != null
                && !apellidos.isBlank()
                && parentesco != null
                && !parentesco.isBlank()
                && telefono != null
                && telefono.matches("\\d{9}");
    }

}
