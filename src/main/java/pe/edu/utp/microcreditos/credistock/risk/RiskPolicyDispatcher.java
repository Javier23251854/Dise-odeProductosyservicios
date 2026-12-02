package pe.edu.utp.microcreditos.credistock.risk;

import java.util.Set;

/**
 * Dispatcher for versioned risk evaluation policies.
 * Routes evaluation requests and snapshot deserialization to the correct engine.
 */
public final class RiskPolicyDispatcher {
  private RiskPolicyDispatcher() {}

  public static final Set<String> SUPPORTED_POLICIES = Set.of(
      RiskEngine.POLICY,
      RiskEngineV2.POLICY
  );

  public static boolean isSupported(String policyId) {
    return policyId != null && SUPPORTED_POLICIES.contains(policyId);
  }

  public static void validatePolicy(String policyId) {
    if (!isSupported(policyId)) {
      throw new IllegalArgumentException("Política de evaluación no soportada: " + policyId);
    }
  }

  public static boolean isV1(String policyId) {
    return RiskEngine.POLICY.equals(policyId);
  }

  public static boolean isV2(String policyId) {
    return RiskEngineV2.POLICY.equals(policyId);
  }
}
