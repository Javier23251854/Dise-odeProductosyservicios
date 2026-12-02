package pe.edu.utp.microcreditos.record;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.model.enums.TipoCuenta;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CuentaBancariaRequest {

    @NotNull(message = "El ID del cliente es obligatorio")
    @Positive(message = "El ID del cliente debe ser positivo")
    private Long idCliente;

    @NotBlank(message = "El banco es obligatorio")
    @Size(max = 100, message = "El banco no puede superar los 100 caracteres")
    private String banco;

    @NotBlank(message = "El número de cuenta es obligatorio")
    @Pattern(regexp = "\\d{9,20}", message = "El número de cuenta debe contener entre 9 y 20 dígitos")
    private String numeroCuenta;

    @NotBlank(message = "El CCI es obligatorio")
    @Pattern(regexp = "\\d{20}", message = "El CCI debe contener 20 dígitos")
    private String cci;

    @NotNull(message = "El tipo de cuenta es obligatorio")
    private TipoCuenta tipoCuenta;
}
