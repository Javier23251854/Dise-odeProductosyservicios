package pe.edu.utp.microcreditos.record;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DesembolsoRequest {

    @NotNull(message = "El ID de la cuenta bancaria es obligatorio")
    @Positive(message = "El ID de la cuenta bancaria debe ser positivo")
    private Long idCuenta;

    @NotBlank(message = "El medio de desembolso es obligatorio")
    @Size(max = 50, message = "El medio de desembolso no puede superar los 50 caracteres")
    private String medioDesembolso;

    @NotBlank(message = "El número de operación es obligatorio")
    @Size(max = 80, message = "El número de operación no puede superar los 80 caracteres")
    private String numeroOperacion;
}
