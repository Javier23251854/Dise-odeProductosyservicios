package pe.edu.utp.microcreditos.credistock.commercial;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.credistock.SecurityFault;
import tools.jackson.databind.json.JsonMapper;

class CommercialReferenceCatalogTest {
  private final JsonMapper json = JsonMapper.builder().build();
  private final String valid = "{\"revision\":\"R08\",\"companies\":[],\"products\":[]}";
  @Test void digestVerifiedAndTamperingRejected(){
    String hash=CommercialReferenceCatalog.digest(valid);
    assertEquals("R08",CommercialReferenceCatalog.verify(json,valid,hash,hash).path("revision").asText());
    assertThrows(SecurityFault.class,()->CommercialReferenceCatalog.verify(json,valid+" ",hash,hash));
    assertThrows(SecurityFault.class,()->CommercialReferenceCatalog.verify(json,valid,"0".repeat(64),hash));
  }
  @Test void wrongContractRejectedEvenWithMatchingDigest(){
    String payload="{\"revision\":\"R07\",\"companies\":[],\"products\":[]}";
    String hash=CommercialReferenceCatalog.digest(payload);
    assertThrows(SecurityFault.class,()->CommercialReferenceCatalog.verify(json,payload,hash,hash));
  }
}
