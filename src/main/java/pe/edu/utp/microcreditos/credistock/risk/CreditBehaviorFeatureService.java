package pe.edu.utp.microcreditos.credistock.risk;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import pe.edu.utp.microcreditos.credistock.finance.FinancialEngine;
import pe.edu.utp.microcreditos.credistock.servicing.ServicingEngine;
import pe.edu.utp.microcreditos.credistock.servicing.ServicingService;
import tools.jackson.databind.json.JsonMapper;

/**
 * Service for computing Credit Behavior features and Credit Behavior Score (CBS)
 * based strictly on internal servicing history (not from commercial orders).
 */
@Service
public class CreditBehaviorFeatureService {

  public static final int MIN_MATURED_INSTALLMENTS = 3;
  private static final Logger LOG = LoggerFactory.getLogger(CreditBehaviorFeatureService.class);
  private static final MathContext MC = MathContext.DECIMAL128;
  private static final BigDecimal HUNDRED = new BigDecimal("100");

  private final JsonMapper json;

  public CreditBehaviorFeatureService() {
    this.json = JsonMapper.builder().findAndAddModules().build();
  }

  @Autowired
  public CreditBehaviorFeatureService(JsonMapper json) {
    this.json = json != null ? json : JsonMapper.builder().findAndAddModules().build();
  }

  public record MaturedInstallment(
      String creditId,
      int installmentNumber,
      LocalDate dueDate,
      LocalDate paidDate,
      int dpd
  ) {}

  private record CapitalAlloc(BigDecimal amount, LocalDate valueDate) {}

  public static CreditBehaviorProfile calculate(
      int previousCredits,
      List<MaturedInstallment> maturedList) {
    if (maturedList == null || maturedList.isEmpty()) {
      return new CreditBehaviorProfile(
          previousCredits,
          0,
          0,
          BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP),
          0,
          false,
          List.of("SIN_HISTORIAL_CREDITICIO_SUFICIENTE")
      );
    }

    int maturedCount = maturedList.size();
    int onTimeCount = 0;
    int maxDpd = 0;

    for (MaturedInstallment inst : maturedList) {
      boolean paidOnTime = inst.paidDate() != null
          && !inst.paidDate().isAfter(inst.dueDate())
          && inst.dpd() <= 0;
      if (paidOnTime) {
        onTimeCount++;
      }
      if (inst.dpd() > maxDpd) {
        maxDpd = inst.dpd();
      }
    }

    BigDecimal onTimeRate = BigDecimal.valueOf(onTimeCount)
        .divide(BigDecimal.valueOf(maturedCount), 4, RoundingMode.HALF_UP);

    boolean sufficient = maturedCount >= MIN_MATURED_INSTALLMENTS;
    List<String> reasons = new ArrayList<>();
    if (!sufficient) {
      reasons.add("CUOTAS_MADURAS_INSUFICIENTES");
    }
    if (maxDpd > 30) {
      reasons.add("ALTO_DPD_HISTORICO");
    }

    return new CreditBehaviorProfile(
        previousCredits,
        maturedCount,
        onTimeCount,
        onTimeRate,
        maxDpd,
        sufficient,
        List.copyOf(reasons)
    );
  }

  private static CreditBehaviorProfile technicalProfile(int previousCredits, String reason) {
    // An incomplete reconstruction is not an absence of credit history.
    return new CreditBehaviorProfile(previousCredits, 0, 0,
        BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP), null, false, List.of(reason));
  }

  public static BigDecimal dpdFactor(int maxDpd) {
    if (maxDpd <= 0) return new BigDecimal("1.00");
    if (maxDpd <= 7) return new BigDecimal("0.90");
    if (maxDpd <= 30) return new BigDecimal("0.70");
    if (maxDpd <= 60) return new BigDecimal("0.40");
    return new BigDecimal("0.20");
  }

  public static BigDecimal calculateScore(CreditBehaviorProfile profile) {
    if (profile == null || !profile.sufficientEvidence()) {
      return null;
    }
    BigDecimal punctualityScore = HUNDRED.multiply(profile.onTimePaymentRate(), MC);
    BigDecimal factor = dpdFactor(profile.maxObservedDpd() == null ? 0 : profile.maxObservedDpd());
    return punctualityScore.multiply(factor, MC).setScale(2, RoundingMode.HALF_UP);
  }

  public CreditBehaviorProfile extractProfile(JdbcTemplate db, String entityId, String commerceId, LocalDate cutoff) {
    if (db == null || entityId == null || commerceId == null || cutoff == null) {
      return calculate(0, Collections.emptyList());
    }

    long cutoffMillis = cutoff.atTime(LocalTime.MAX).atZone(ZoneOffset.UTC).toInstant().toEpochMilli();
    java.sql.Date cutoffSqlDate = java.sql.Date.valueOf(cutoff);

    // 1. Accepted offers as-of cutoff. cs_credit_acceptance is durable evidence;
    // o.status can later change (e.g. cancellation) and must not rewrite history.
    // Require that the offer itself already existed at the same cutoff.
    Integer prevCreditsObj = db.queryForObject(
        "select count(distinct o.id) " +
        "from cs_credit_offer o " +
        "join cs_credit_acceptance a on a.offer_id = o.id and a.entity_id = o.entity_id " +
        "where o.entity_id = ? and o.commerce_id = ? " +
        "  and o.created_at <= ? and a.accepted_at <= ?",
        Integer.class,
        entityId,
        commerceId,
        cutoffMillis,
        cutoffMillis);
    int prevCredits = prevCreditsObj != null ? prevCreditsObj : 0;

    // Failure in Modelo A retrieval must never masquerade as an empty credit history.
    try {
      Integer condCreditsObj = db.queryForObject(
          "select count(distinct cr.id) " +
          "from cs_conditional_tranche_credit cr " +
          "join cs_conditional_disbursement_tranche t on t.id = cr.tranche_id and t.entity_id = cr.entity_id " +
          "join cs_conditional_commitment c on c.id = t.commitment_id and c.entity_id = t.entity_id " +
          "where cr.entity_id = ? and c.commerce_id = ? " +
          "  and cr.created_at <= ? and cr.effective_date <= ?",
          Integer.class,
          entityId,
          commerceId,
          cutoffMillis,
          cutoffSqlDate);
      if (condCreditsObj != null) {
        prevCredits += condCreditsObj;
      }
    } catch (Exception error) {
      LOG.warn("CBS Modelo A: no fue posible contar créditos confirmados", error);
      return technicalProfile(prevCredits, "FALLO_TECNICO_CONSULTA_MODELO_A");
    }

    // 2. Query servicing accounts for this entity and commerce originated on or before cutoff
    var accountRows = db.queryForList(
        "select sa.id, sa.credit_id, sa.snapshot_json " +
        "from cs_servicing_account sa " +
        "join cs_originated_credit c on c.id = sa.credit_id and c.entity_id = sa.entity_id " +
        "where sa.entity_id = ? and sa.commerce_id = ? " +
        // The current status may have changed after the evaluation cutoff. The
        // servicing account plus the credit creation/effective dates provide the
        // historical evidence without relying on that mutable status.
        "  and c.created_at <= ? " +
        "  and (c.effective_date is null or c.effective_date <= ?) " +
        "order by sa.id",
        entityId,
        commerceId,
        cutoffMillis,
        cutoffSqlDate);

    List<Map<String, Object>> condCreditRows = Collections.emptyList();
    try {
      condCreditRows = db.queryForList(
          "select cr.id, cr.tranche_id, cr.schedule_json, cr.effective_date, cr.created_at " +
          "from cs_conditional_tranche_credit cr " +
          "join cs_conditional_disbursement_tranche t on t.id = cr.tranche_id and t.entity_id = cr.entity_id " +
          "join cs_conditional_commitment c on c.id = t.commitment_id and c.entity_id = t.entity_id " +
          "where cr.entity_id = ? and c.commerce_id = ? " +
          "  and cr.created_at <= ? and cr.effective_date <= ? " +
          "order by cr.created_at, cr.id",
          entityId,
          commerceId,
          cutoffMillis,
          cutoffSqlDate);
    } catch (Exception error) {
      LOG.warn("CBS Modelo A: no fue posible recuperar créditos al corte", error);
      return technicalProfile(prevCredits, "FALLO_TECNICO_CONSULTA_MODELO_A");
    }

    if (accountRows.isEmpty() && condCreditRows.isEmpty()) {
      return calculate(prevCredits, Collections.emptyList());
    }

    List<String> accountIds = accountRows.stream().map(r -> (String) r.get("id")).toList();
    List<String> creditIds = accountRows.stream()
        .map(r -> (String) r.get("credit_id"))
        .filter(Objects::nonNull)
        .distinct()
        .toList();

    // 3. Batch query schedule versions as-of cutoff (order by version_no desc)
    Map<String, String> activeScheduleJsons = new HashMap<>();
    if (!accountIds.isEmpty()) {
      String inAcc = String.join(",", Collections.nCopies(accountIds.size(), "?"));
      List<Object> schedParams = new ArrayList<>();
      schedParams.add(entityId);
      schedParams.addAll(accountIds);
      schedParams.add(cutoffMillis);
      var schedRows = db.queryForList(
          "select account_id, version_no, schedule_json " +
          "from cs_schedule_version " +
          "where entity_id = ? and account_id in (" + inAcc + ") and created_at <= ? " +
          "order by account_id, version_no desc",
          schedParams.toArray());

      for (var sRow : schedRows) {
        String accId = (String) sRow.get("account_id");
        activeScheduleJsons.putIfAbsent(accId, (String) sRow.get("schedule_json"));
      }
    }

    // 4. Batch query payment applications as-of cutoff
    Map<String, List<Map<String, Object>>> paymentsByAccount = new HashMap<>();
    List<String> applicationIds = new ArrayList<>();
    List<Map<String, Object>> payRows = Collections.emptyList();
    if (!accountIds.isEmpty()) {
      String inAcc = String.join(",", Collections.nCopies(accountIds.size(), "?"));
      List<Object> payParams = new ArrayList<>();
      payParams.add(entityId);
      payParams.addAll(accountIds);
      payParams.add(cutoffMillis);
      payParams.add(cutoffSqlDate);
      payParams.add(cutoffMillis);
      payRows = db.queryForList(
          "select id, account_id, amount, value_date, choice, created_at " +
          "from cs_payment_application " +
          "where entity_id = ? and account_id in (" + inAcc + ") " +
          "  and (reversed = false or (reversed_at is not null and reversed_at > ?)) " +
          "  and value_date <= ? and created_at <= ? " +
          "order by account_id, value_date asc, created_at asc",
          payParams.toArray());

      for (var pRow : payRows) {
        String accId = (String) pRow.get("account_id");
        paymentsByAccount.computeIfAbsent(accId, k -> new ArrayList<>()).add(pRow);
        applicationIds.add((String) pRow.get("id"));
      }
    }

    // 5. Batch query payment allocations as-of cutoff
    Map<String, List<Map<String, Object>>> allocationsByAccount = new HashMap<>();
    if (!applicationIds.isEmpty()) {
      String inApp = String.join(",", Collections.nCopies(applicationIds.size(), "?"));
      List<Object> allocParams = new ArrayList<>();
      allocParams.add(entityId);
      allocParams.addAll(applicationIds);
      allocParams.add(cutoffSqlDate);
      var allocRows = db.queryForList(
          "select application_id, component, installment_no, amount, value_date " +
          "from cs_payment_allocation " +
          "where entity_id = ? and application_id in (" + inApp + ") and value_date <= ? " +
          "order by value_date asc",
          allocParams.toArray());

      Map<String, String> appToAccount = new HashMap<>();
      for (var pRow : payRows) {
        appToAccount.put((String) pRow.get("id"), (String) pRow.get("account_id"));
      }
      for (var aRow : allocRows) {
        String appId = (String) aRow.get("application_id");
        String accId = appToAccount.get(appId);
        if (accId != null) {
          allocationsByAccount.computeIfAbsent(accId, k -> new ArrayList<>()).add(aRow);
        }
      }
    }

    // 6. Batch query credit adjustments as-of cutoff
    Map<String, List<Map<String, Object>>> adjustmentsByCredit = new HashMap<>();
    if (!creditIds.isEmpty()) {
      String inCred = String.join(",", Collections.nCopies(creditIds.size(), "?"));
      List<Object> adjParams = new ArrayList<>();
      adjParams.add(entityId);
      adjParams.addAll(creditIds);
      adjParams.add(cutoffSqlDate);
      adjParams.add(cutoffMillis);
      var adjRows = db.queryForList(
          "select id, credit_id, delta, value_date, reversal_of " +
          "from cs_credit_adjustment " +
          "where entity_id = ? and credit_id in (" + inCred + ") and value_date <= ? and created_at <= ? " +
          "order by value_date asc, created_at asc, id asc",
          adjParams.toArray());

      for (var adjRow : adjRows) {
        String cId = (String) adjRow.get("credit_id");
        adjustmentsByCredit.computeIfAbsent(cId, k -> new ArrayList<>()).add(adjRow);
      }
    }

    // 7. Reconstruct matured installments across accounts
    List<MaturedInstallment> maturedList = new ArrayList<>();
    List<String> technicalFailureReasons = new ArrayList<>();

    for (var accRow : accountRows) {
      String accId = (String) accRow.get("id");
      String creditId = (String) accRow.get("credit_id");
      String snapshotJson = (String) accRow.get("snapshot_json");

      FinancialEngine.Schedule baseSchedule = null;
      BigDecimal nominalLateRate = null;

      // Step A: Parse base contractual snapshot for schedule and nominalLateRate
      if (snapshotJson == null || snapshotJson.isBlank()) {
        technicalFailureReasons.add("FALLO_TECNICO_SNAPSHOT_INVALIDO");
        continue;
      }

      try {
        var tree = json.readTree(snapshotJson);
        if (tree.has("nominalLateRate") && !tree.get("nominalLateRate").isNull()) {
          nominalLateRate = new BigDecimal(tree.path("nominalLateRate").asText());
        }
        if (tree.has("schedule")) {
          baseSchedule = json.treeToValue(tree.get("schedule"), FinancialEngine.Schedule.class);
        } else if (tree.has("installments")) {
          baseSchedule = json.treeToValue(tree, FinancialEngine.Schedule.class);
        }
        if (nominalLateRate == null || baseSchedule == null) {
          var snap = json.readValue(snapshotJson, ServicingService.Snapshot.class);
          if (baseSchedule == null) baseSchedule = snap.schedule();
          if (nominalLateRate == null) nominalLateRate = snap.nominalLateRate();
        }
      } catch (Exception e) {
        technicalFailureReasons.add("FALLO_TECNICO_SNAPSHOT_INVALIDO");
        continue;
      }

      if (nominalLateRate == null) {
        technicalFailureReasons.add("FALLO_TECNICO_TASA_MORA_NO_DISPONIBLE");
        continue;
      }

      // Step B: Select applicable schedule (versioned if present as-of cutoff, else base schedule)
      FinancialEngine.Schedule schedule = baseSchedule;
      String schedJson = activeScheduleJsons.get(accId);
      if (schedJson != null && !schedJson.isBlank()) {
        try {
          schedule = json.readValue(schedJson, FinancialEngine.Schedule.class);
          if (schedule == null || schedule.installments() == null || schedule.installments().isEmpty()) {
            technicalFailureReasons.add("FALLO_TECNICO_CRONOGRAMA_VERSIONADO_CORRUPTO");
            continue;
          }
        } catch (Exception e) {
          technicalFailureReasons.add("FALLO_TECNICO_CRONOGRAMA_VERSIONADO_CORRUPTO");
          continue;
        }
      }

      if (schedule == null || schedule.installments() == null || schedule.installments().isEmpty()) {
        technicalFailureReasons.add("FALLO_TECNICO_SNAPSHOT_INVALIDO");
        continue;
      }

      var accAllocations = allocationsByAccount.getOrDefault(accId, Collections.emptyList());
      var accPayments = paymentsByAccount.getOrDefault(accId, Collections.emptyList());
      var accAdjustments = adjustmentsByCredit.getOrDefault(creditId, Collections.emptyList());

      Map<Integer, List<CapitalAlloc>> capitalAllocations = new HashMap<>();
      ServicingEngine.Position enginePosition = null;

      if (!accAllocations.isEmpty() && accAdjustments.isEmpty()) {
        for (var aRow : accAllocations) {
          String comp = (String) aRow.get("component");
          if ("CAPITAL".equalsIgnoreCase(comp)) {
            Integer instNo = (Integer) aRow.get("installment_no");
            if (instNo != null) {
              BigDecimal amt = (BigDecimal) aRow.get("amount");
              LocalDate valDate = aRow.get("value_date") instanceof java.sql.Date sd
                  ? sd.toLocalDate()
                  : LocalDate.parse(aRow.get("value_date").toString());
              capitalAllocations.computeIfAbsent(instNo, k -> new ArrayList<>())
                  .add(new CapitalAlloc(amt, valDate));
            }
          }
        }
      } else if (!accPayments.isEmpty() || !accAdjustments.isEmpty()) {
        List<ServicingEngine.Payment> enginePayments = new ArrayList<>();
        long seq = 1;
        for (var pRow : accPayments) {
          BigDecimal amt = (BigDecimal) pRow.get("amount");
          LocalDate valDate = pRow.get("value_date") instanceof java.sql.Date sd
              ? sd.toLocalDate()
              : LocalDate.parse(pRow.get("value_date").toString());
          String choice = (String) pRow.get("choice");
          long pSeq = pRow.get("created_at") != null ? ((Number) pRow.get("created_at")).longValue() : seq++;
          enginePayments.add(new ServicingEngine.Payment((String) pRow.get("id"), amt, valDate, choice, pSeq));
        }
        List<ServicingEngine.Adjustment> engineAdjustments = new ArrayList<>();
        for (var adjRow : accAdjustments) {
          BigDecimal delta = (BigDecimal) adjRow.get("delta");
          LocalDate valDate = adjRow.get("value_date") instanceof java.sql.Date sd
              ? sd.toLocalDate()
              : LocalDate.parse(adjRow.get("value_date").toString());
          engineAdjustments.add(new ServicingEngine.Adjustment(
              (String) adjRow.get("id"), delta, valDate, (String) adjRow.get("reversal_of"), seq++));
        }
        try {
          enginePosition = ServicingEngine.calculateWithPayments(
              schedule, engineAdjustments, enginePayments, nominalLateRate, cutoff);
          for (var res : enginePosition.appliedPayments()) {
            LocalDate valDate = null;
            for (var p : enginePayments) {
              if (p.id().equals(res.paymentId())) {
                valDate = p.valueDate();
                break;
              }
            }
            if (valDate == null) valDate = cutoff;
            for (var line : res.lines()) {
              if ("CAPITAL".equalsIgnoreCase(line.component()) && line.installmentNo() != null) {
                capitalAllocations.computeIfAbsent(line.installmentNo(), k -> new ArrayList<>())
                    .add(new CapitalAlloc(line.amount(), valDate));
              }
            }
          }
        } catch (Exception e) {
          technicalFailureReasons.add("FALLO_TECNICO_CALCULO_SERVICING");
          continue;
        }
      }

      for (var inst : schedule.installments()) {
        LocalDate dueDate = inst.dueDate();
        if (dueDate.isAfter(cutoff)) {
          // Future installment: not yet matured
          continue;
        }

        BigDecimal requiredPrincipal = inst.principal();
        var allocs = capitalAllocations.getOrDefault(inst.number(), Collections.emptyList());
        allocs.sort(Comparator.comparing(CapitalAlloc::valueDate));

        BigDecimal cumCapital = BigDecimal.ZERO;
        LocalDate paidDate = null;
        for (var alloc : allocs) {
          cumCapital = cumCapital.add(alloc.amount());
          if (cumCapital.compareTo(requiredPrincipal) >= 0) {
            paidDate = alloc.valueDate();
            break;
          }
        }

        // Also check if engine position satisfied installment via adjustment
        if (paidDate == null && enginePosition != null && inst.number() <= enginePosition.principalSchedule().size()) {
          var row = enginePosition.principalSchedule().get(inst.number() - 1);
          if (row.adjustedPrincipal().signum() == 0) {
            paidDate = inst.dueDate();
          }
        }

        int dpd;
        if (paidDate != null) {
          if (!paidDate.isAfter(dueDate)) {
            dpd = 0;
          } else {
            dpd = (int) ChronoUnit.DAYS.between(dueDate, paidDate);
          }
        } else {
          dpd = (int) ChronoUnit.DAYS.between(dueDate, cutoff);
        }

        maturedList.add(new MaturedInstallment(
            creditId != null ? creditId : accId,
            inst.number(),
            dueDate,
            paidDate,
            dpd
        ));
      }
    }

    // Process confirmed Modelo A tranche credits as-of cutoff
    for (var cRow : condCreditRows) {
      String cCreditId = (String) cRow.get("id");
      String schedJson = (String) cRow.get("schedule_json");
      FinancialEngine.Schedule schedule = null;
      try {
        if (schedJson != null && !schedJson.isBlank()) {
          schedule = json.readValue(schedJson, FinancialEngine.Schedule.class);
        }
      } catch (Exception e) {
        technicalFailureReasons.add("FALLO_TECNICO_SNAPSHOT_INVALIDO");
        continue;
      }
      if (schedule == null || schedule.installments() == null || schedule.installments().isEmpty()) {
        technicalFailureReasons.add("FALLO_TECNICO_SNAPSHOT_INVALIDO");
        continue;
      }

      List<ServicingEngine.Payment> enginePayments = new ArrayList<>();
      try {
        var pRows = db.queryForList(
            "select id, amount, value_date, sequence_no, created_at " +
            "from cs_conditional_tranche_payment " +
            "where entity_id = ? and credit_id = ? and value_date <= ? and created_at <= ? " +
            "order by value_date asc, sequence_no asc",
            entityId, cCreditId, cutoffSqlDate, cutoffMillis);
        for (var pRow : pRows) {
          BigDecimal amt = (BigDecimal) pRow.get("amount");
          LocalDate valDate = pRow.get("value_date") instanceof java.sql.Date sd
              ? sd.toLocalDate()
              : LocalDate.parse(pRow.get("value_date").toString());
          long pSeq = pRow.get("sequence_no") != null ? ((Number) pRow.get("sequence_no")).longValue() : 1;
          enginePayments.add(new ServicingEngine.Payment((String) pRow.get("id"), amt, valDate, "PREPAGO_PLAZO", pSeq));
        }
      } catch (Exception error) {
        LOG.warn("CBS Modelo A: no fue posible recuperar pagos del tramo", error);
        technicalFailureReasons.add("FALLO_TECNICO_CONSULTA_SERVICING_MODELO_A");
        continue;
      }

      List<ServicingEngine.Adjustment> engineAdjustments = new ArrayList<>();
      try {
        var adjRows = db.queryForList(
            "select id, delta, value_date, reversal_of, sequence_no, created_at " +
            "from cs_conditional_tranche_adjustment " +
            "where entity_id = ? and credit_id = ? and value_date <= ? and created_at <= ? " +
            "order by value_date asc, sequence_no asc",
            entityId, cCreditId, cutoffSqlDate, cutoffMillis);
        for (var adjRow : adjRows) {
          BigDecimal delta = (BigDecimal) adjRow.get("delta");
          LocalDate valDate = adjRow.get("value_date") instanceof java.sql.Date sd
              ? sd.toLocalDate()
              : LocalDate.parse(adjRow.get("value_date").toString());
          long aSeq = adjRow.get("sequence_no") != null ? ((Number) adjRow.get("sequence_no")).longValue() : 1;
          engineAdjustments.add(new ServicingEngine.Adjustment((String) adjRow.get("id"), delta, valDate, (String) adjRow.get("reversal_of"), aSeq));
        }
      } catch (Exception error) {
        LOG.warn("CBS Modelo A: no fue posible recuperar ajustes del tramo", error);
        technicalFailureReasons.add("FALLO_TECNICO_CONSULTA_SERVICING_MODELO_A");
        continue;
      }

      Map<Integer, List<CapitalAlloc>> capitalAllocations = new HashMap<>();
      ServicingEngine.Position enginePosition = null;

      try {
        enginePosition = ServicingEngine.calculateWithPayments(
            schedule, engineAdjustments, enginePayments, BigDecimal.ZERO, cutoff);
        for (var res : enginePosition.appliedPayments()) {
          LocalDate valDate = null;
          for (var p : enginePayments) {
            if (p.id().equals(res.paymentId())) {
              valDate = p.valueDate();
              break;
            }
          }
          if (valDate == null) valDate = cutoff;
          for (var line : res.lines()) {
            if ("CAPITAL".equalsIgnoreCase(line.component()) && line.installmentNo() != null) {
              capitalAllocations.computeIfAbsent(line.installmentNo(), k -> new ArrayList<>())
                  .add(new CapitalAlloc(line.amount(), valDate));
            }
          }
        }
      } catch (Exception e) {
        technicalFailureReasons.add("FALLO_TECNICO_CALCULO_SERVICING");
        continue;
      }

      for (var inst : schedule.installments()) {
        LocalDate dueDate = inst.dueDate();
        if (dueDate.isAfter(cutoff)) {
          continue;
        }

        BigDecimal requiredPrincipal = inst.principal();
        var allocs = capitalAllocations.getOrDefault(inst.number(), Collections.emptyList());
        allocs.sort(Comparator.comparing(CapitalAlloc::valueDate));

        BigDecimal cumCapital = BigDecimal.ZERO;
        LocalDate paidDate = null;
        for (var alloc : allocs) {
          cumCapital = cumCapital.add(alloc.amount());
          if (cumCapital.compareTo(requiredPrincipal) >= 0) {
            paidDate = alloc.valueDate();
            break;
          }
        }

        if (paidDate == null && enginePosition != null && inst.number() <= enginePosition.principalSchedule().size()) {
          var row = enginePosition.principalSchedule().get(inst.number() - 1);
          if (row.adjustedPrincipal().signum() == 0) {
            paidDate = inst.dueDate();
          }
        }

        int dpd;
        if (paidDate != null) {
          if (!paidDate.isAfter(dueDate)) {
            dpd = 0;
          } else {
            dpd = (int) ChronoUnit.DAYS.between(dueDate, paidDate);
          }
        } else {
          dpd = (int) ChronoUnit.DAYS.between(dueDate, cutoff);
        }

        maturedList.add(new MaturedInstallment(
            cCreditId,
            inst.number(),
            dueDate,
            paidDate,
            dpd
        ));
      }
    }

    if (!technicalFailureReasons.isEmpty()) {
      return new CreditBehaviorProfile(
          prevCredits,
          0,
          0,
          BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP),
          null,
          false,
          List.copyOf(technicalFailureReasons)
      );
    }

    maturedList.sort(Comparator.comparing(MaturedInstallment::dueDate)
        .thenComparingInt(MaturedInstallment::installmentNumber));

    return calculate(prevCredits, maturedList);
  }
}

