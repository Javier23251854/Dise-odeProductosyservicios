package pe.edu.utp.microcreditos.credistock.commercial;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class CommercialRealOrderPolicyTest {
  private MockEnvironment env(boolean enable,String... profiles) {
    var e=new MockEnvironment();e.setActiveProfiles(profiles);
    e.setProperty("app.commercial.real-orders.enabled",Boolean.toString(enable));return e;
  }
  @Test void explicitLocalOnly() {
    assertTrue(CommercialRuntimePolicy.realOrders(env(true,"local")));
    assertFalse(CommercialRuntimePolicy.realOrders(env(false,"local")));
    assertFalse(CommercialRuntimePolicy.realOrders(env(true,"prod")));
    assertFalse(CommercialRuntimePolicy.realOrders(env(true,"demo")));
    assertFalse(CommercialRuntimePolicy.realOrders(env(true,"test")));
    assertFalse(CommercialRuntimePolicy.realOrders(env(true,"local","test")));
    assertFalse(CommercialRuntimePolicy.realOrders(env(true)));
    assertFalse(CommercialRuntimePolicy.realOrders(null));
  }
}
