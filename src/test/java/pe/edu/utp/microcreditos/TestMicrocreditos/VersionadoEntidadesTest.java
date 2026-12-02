package pe.edu.utp.microcreditos.TestMicrocreditos;

import jakarta.persistence.Version;
import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.model.Credito;
import pe.edu.utp.microcreditos.model.CronogramaPago;
import pe.edu.utp.microcreditos.model.Cuota;
import pe.edu.utp.microcreditos.model.Mora;
import pe.edu.utp.microcreditos.model.Reprogramacion;
import pe.edu.utp.microcreditos.model.SolicitudCredito;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VersionadoEntidadesTest {

    @Test
    void entidadesFinancierasTienenUnaSolaVersionJpa() {
        List<Class<?>> entidades = List.of(
                SolicitudCredito.class,
                Credito.class,
                CronogramaPago.class,
                Cuota.class,
                Mora.class,
                Reprogramacion.class
        );

        entidades.forEach(entidad -> {
            List<Field> camposVersionados =
                    Arrays.stream(
                                    entidad.getDeclaredFields()
                            )
                            .filter(campo ->
                                    campo.isAnnotationPresent(
                                            Version.class
                                    )
                            )
                            .toList();

            assertEquals(
                    1,
                    camposVersionados.size(),
                    () -> entidad.getSimpleName()
                            + " debe declarar exactamente "
                            + "un campo @Version"
            );

            assertEquals(
                    Long.class,
                    camposVersionados.getFirst().getType(),
                    () -> "La versión de "
                            + entidad.getSimpleName()
                            + " debe ser de tipo Long"
            );
        });
    }
}