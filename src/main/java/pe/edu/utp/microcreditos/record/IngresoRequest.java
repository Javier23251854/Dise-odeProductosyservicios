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
public class IngresoRequest {

    @NotNull(message = "El monto mensual es obligatorio")
    @Positive(message = "El monto mensual debe ser mayor a cero")
    private Double montoMensual;

    @NotBlank(message = "El tipo de ingreso es obligatorio")
    @Size(max = 50, message = "El tipo de ingreso no puede superar los 50 caracteres")
    private String tipoIngreso;

    @NotBlank(message = "La fuente de ingreso es obligatoria")
    @Size(max = 150, message = "La fuente de ingreso no puede superar los 150 caracteres")
    private String fuenteIngreso;
}
