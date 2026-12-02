package pe.edu.utp.microcreditos.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.model.enums.TipoCuenta;

/**
 * Cuenta bancaria de un cliente para recibir desembolsos.
 * Contiene el banco, número de cuenta, CCI, tipo de cuenta y referencia al cliente.
 * El tipo de cuenta determina qué medios de desembolso están permitidos.
 */
@Entity
@Table(name = "cuenta_bancaria")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CuentaBancaria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_cuenta")
    private Long idCuenta;

    @Column(name = "banco", nullable = false, length = 100)
    private String banco;

    @Column(name = "numero_cuenta", nullable = false, unique = true, length = 30)
    private String numeroCuenta;

    @Column(name = "cci", nullable = false, unique = true, length = 30)
    private String cci;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_cuenta", nullable = false, length = 30)
    private TipoCuenta tipoCuenta;

    @ManyToOne
    @JoinColumn(name = "id_cliente", nullable = false)
    private Cliente cliente;

    /**
     * Valida que todos los campos requeridos estén completos.
     *
     * @return true si la cuenta tiene todos los datos necesarios
     */
    public boolean validarCuenta() {
        return numeroCuenta != null && !numeroCuenta.isBlank()
                && cci != null && !cci.isBlank()
                && banco != null && !banco.isBlank()
                && tipoCuenta != null;
    }

    /**
     * Actualiza los datos de la cuenta bancaria.
     *
     * @param banco nuevo banco
     * @param numeroCuenta nuevo número de cuenta
     * @param cci nuevo CCI
     * @param tipoCuenta nuevo tipo de cuenta
     */
    public void actualizarDatos(String banco, String numeroCuenta, String cci, TipoCuenta tipoCuenta) {
        if (banco == null || banco.isBlank()) {
            throw new IllegalArgumentException("El banco es obligatorio");
        }
        if (numeroCuenta == null || numeroCuenta.isBlank()) {
            throw new IllegalArgumentException("El número de cuenta es obligatorio");
        }
        if (cci == null || cci.isBlank()) {
            throw new IllegalArgumentException("El CCI es obligatorio");
        }
        if (tipoCuenta == null) {
            throw new IllegalArgumentException("El tipo de cuenta es obligatorio");
        }
        this.banco = banco;
        this.numeroCuenta = numeroCuenta;
        this.cci = cci;
        this.tipoCuenta = tipoCuenta;
    }

    /**
     * Verifica si el medio de desembolso es permitido por el tipo de cuenta.
     *
     * @param medioDesembolso medio a verificar (ej. "TRANSFERENCIA_BANCARIA")
     * @return true si el medio es permitido
     */
    public boolean permiteDesembolsoPor(String medioDesembolso) {
        return tipoCuenta != null && tipoCuenta.permiteMedioDesembolso(medioDesembolso);
    }
}