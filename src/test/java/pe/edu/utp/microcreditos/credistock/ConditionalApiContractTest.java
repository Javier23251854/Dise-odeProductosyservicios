package pe.edu.utp.microcreditos.credistock;

import static org.junit.jupiter.api.Assertions.*;
import java.lang.reflect.Method;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import pe.edu.utp.microcreditos.credistock.conditional.ConditionalApiController;

/** M7 reflection-level REST contract; no external Spring or database calls. */
class ConditionalApiContractTest {
  @Test void modelAIsOptInAndDoesNotOverrideLegacy() {
    assertArrayEquals(new String[]{"/api/credistock/v1"},
        ConditionalApiController.class.getAnnotation(RequestMapping.class).value());
    Set<String> keys=new HashSet<>();
    for(Method method: ConditionalApiController.class.getDeclaredMethods()) {
      GetMapping get=method.getAnnotation(GetMapping.class);
      PostMapping post=method.getAnnotation(PostMapping.class);
      if(get==null && post==null) continue;
      String verb=get!=null?"GET":"POST";
      String[] paths=get!=null?get.value():post.value();
      for(String p:paths) {
        assertTrue(keys.add(verb+" "+p),"Duplicated Modelo A route "+p);
        assertFalse(p.startsWith("/origination") || p.startsWith("/fulfillment") || p.startsWith("/risk"),
            "Must not shadow historical endpoints");
      }
    }
    assertTrue(keys.contains("POST /conditional-commitments/{id}/accept"));
    assertTrue(keys.contains("POST /conditional-goods-cases/{id}/movements"));
    assertTrue(keys.contains("POST /conditional-commitments/{id}/funding-allocations"));
    assertTrue(keys.contains("POST /conditional-tranches/{id}/send-simulated"));
    assertTrue(keys.contains("POST /conditional-tranches/{id}/resolve-simulation"));
    assertTrue(keys.contains("GET /conditional-credits/{id}/payment-version"));
    assertTrue(keys.contains("POST /conditional-credits/{id}/payments-simulated"));
    assertTrue(keys.contains("POST /conditional-credits/{id}/disputes"));
    assertTrue(keys.contains("GET /conditional-credits/{id}/disputes"));
    assertTrue(keys.contains("POST /conditional-disputes/{id}/supplier-refunds"));
    assertTrue(keys.contains("POST /conditional-supplier-refunds/{id}/dispatch-simulated"));
    assertTrue(keys.contains("POST /conditional-refund-outbox/{id}/resolve-simulation"));
    assertTrue(keys.contains("GET /conditional-credits/{id}/adjustments"));
  }
}
