package pe.edu.utp.microcreditos.credistock.risk;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import pe.edu.utp.microcreditos.credistock.finance.FinancialEngine;

/**
 * Common sealed interface for versioned risk evaluation snapshots.
 * Allows polymorphic handling of metadata while preserving exact snapshot serialization format.
 */
public sealed interface RiskSnapshot permits RiskEvaluation.Snapshot, RiskSnapshotV2 {
  String id();

  String entityId();

  String actor();

  long knownAt();

  LocalDate cutoff();

  FinancialEngine.Schedule schedule();

  RiskEngine.Input financialInput();

  String businessFingerprint();

  Map<String, Object> orderRevision();

  List<Map<String, Object>> commercialHistory();

  Map<String, Object> lineAtCapture();

  Map<String, Object> poolAtCapture();
}
