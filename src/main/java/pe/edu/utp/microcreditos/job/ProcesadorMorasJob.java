package pe.edu.utp.microcreditos.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import pe.edu.utp.microcreditos.service.MoraService;

@Slf4j
@Component
@RequiredArgsConstructor
public class ProcesadorMorasJob {

    private final MoraService moraService;

    // Se ejecuta todos los días a la 1:00 AM automáticamente
    @Scheduled(cron = "${app.jobs.moras.cron:-}", zone = "America/Lima")
    public void procesarMorasDiarias() {
        log.info("Iniciando proceso batch nocturno: Actualización de moras de cuotas vencidas...");
        try {
            moraService.actualizarMoraDeCuotasVencidas();
            log.info("Proceso batch de moras finalizado con éxito.");
        } catch (Exception e) {
            log.error("Error crítico durante la actualización masiva de moras: ", e);
        }
    }
}