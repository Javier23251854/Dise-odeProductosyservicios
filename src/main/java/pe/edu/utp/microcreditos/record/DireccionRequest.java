package pe.edu.utp.microcreditos.record;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DireccionRequest {

    @NotBlank(message = "El departamento es obligatorio")
    @Size(max = 80, message = "El departamento no puede superar los 80 caracteres")
    private String departamento;

    @NotBlank(message = "La provincia es obligatoria")
    @Size(max = 80, message = "La provincia no puede superar los 80 caracteres")
    private String provincia;

    @NotBlank(message = "El distrito es obligatorio")
    @Size(max = 80, message = "El distrito no puede superar los 80 caracteres")
    private String distrito;

    @NotBlank(message = "El detalle de la dirección es obligatorio")
    @Size(max = 250, message = "La dirección no puede superar los 250 caracteres")
    private String direccionDetalle;

    @Size(max = 250, message = "La referencia no puede superar los 250 caracteres")
    private String referencia;
}
