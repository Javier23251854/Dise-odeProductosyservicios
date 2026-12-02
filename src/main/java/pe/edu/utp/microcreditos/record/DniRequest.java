package pe.edu.utp.microcreditos.record;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DniRequest {

    @NotBlank(message = "El número de DNI es obligatorio")
    @Pattern(regexp = "\\d{8}", message = "El DNI debe contener 8 dígitos")
    private String numeroDni;

    @NotNull(message = "La fecha de emisión es obligatoria")
    @PastOrPresent(message = "La fecha de emisión no puede estar en el futuro")
    private LocalDate fechaEmision;

    @NotNull(message = "La fecha de caducidad es obligatoria")
    @Future(message = "La fecha de caducidad debe ser futura")
    private LocalDate fechaCaducidad;
}
