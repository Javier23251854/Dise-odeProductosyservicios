package pe.edu.utp.microcreditos.credistock.state;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/**
 * Endpoints REST para las 5 mǭquinas de estado de B02.04.
 * R02C: Transiciones genricas desactivadas. Cada hecho tiene un mdulo responsable 
 * (ej. FulfillmentService para RESERVAS, SupportService para DISPUTAS) que invoca 
 * internamente a StateMachineService cumpliendo sus precondiciones.
 */
@RestController
@RequestMapping("/api/credistock/v1/estados")
public class StateMachineApiController {

    private final StateMachineService service;

    public StateMachineApiController(StateMachineService service) { this.service = service; }

    /* R02C: Desactivado para evitar transiciones sin precondiciones.
    @PostMapping("/identidad/{id}/transicion")
    public Object transitionIdentidad(@PathVariable String id,
            @Valid @RequestBody StateRequests.IdentidadTransition q) {
        return service.transitionIdentidad(new StateRequests.IdentidadTransition(id, q.newStatus(), q.note()));
    }

    @PostMapping("/disputas")
    public Object openDisputa(@Valid @RequestBody StateRequests.DisputaOpen q) {
        return service.openDisputa(q);
    }

    @PostMapping("/disputas/{id}/transicion")
    public Object transitionDisputa(@PathVariable String id,
            @Valid @RequestBody StateRequests.DisputaTransition q) {
        return service.transitionDisputa(new StateRequests.DisputaTransition(id, q.newStatus(), q.resolution()));
    }

    @PostMapping("/reintegros")
    public Object createReintegro(@Valid @RequestBody StateRequests.ReintegroCreate q) {
        return service.createReintegro(q);
    }

    @PostMapping("/reintegros/{id}/transicion")
    public Object transitionReintegro(@PathVariable String id,
            @Valid @RequestBody StateRequests.ReintegroTransition q) {
        return service.transitionReintegro(new StateRequests.ReintegroTransition(id, q.newStatus()));
    }

    @PostMapping("/reservas")
    public Object createReserva(@Valid @RequestBody StateRequests.ReservaCreate q) {
        return service.createReserva(q);
    }

    @PostMapping("/reservas/{id}/consumir")
    public Object consumeReserva(@PathVariable String id) {
        return service.consumeReserva(id);
    }

    @PostMapping("/reservas/{id}/liberar")
    public Object liberarReserva(@PathVariable String id) {
        return service.liberarReserva(id);
    }

    @PostMapping("/politicas")
    public Object createPolitica(@Valid @RequestBody StateRequests.PoliticaCreate q) {
        return service.createPolitica(q);
    }

    @PostMapping("/politicas/{id}/transicion")
    public Object transitionPolitica(@PathVariable String id,
            @Valid @RequestBody StateRequests.PoliticaTransition q) {
        return service.transitionPolitica(new StateRequests.PoliticaTransition(id, q.newStatus()));
    }
    */
}
