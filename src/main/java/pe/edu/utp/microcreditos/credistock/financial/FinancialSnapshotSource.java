package pe.edu.utp.microcreditos.credistock.financial;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.credistock.CryptoSupport;
import pe.edu.utp.microcreditos.credistock.SecurityFault;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import pe.edu.utp.microcreditos.credistock.finance.FinancialEngine;
import pe.edu.utp.microcreditos.credistock.servicing.ServicingEngine;
import pe.edu.utp.microcreditos.credistock.servicing.ServicingService;

/**
 * MS5-B Financial Snapshot Provider (C4 Anti-Corruption Layer).
 * C4 remains the single source of truth and authority for all financial state.
 * Emits consistent read snapshots covering both traditional and conditional tranche credit families.
 * Integrity guaranteed via cryptographic hashes, canonical models, and deterministic domain calculations.
 */
@RestController
@RequestMapping("/api/credistock/v1/internal/ms5/financial")
public class FinancialSnapshotSource {

    private final CommercialSupport support;
    private final String internalToken;
    private final boolean enabled;

    public FinancialSnapshotSource(CommercialSupport support,
                                   @Value("${MS5_INTERNAL_TOKEN:${ms5.internal-token:}}") String token,
                                   @Value("${MS5_SNAPSHOT_ENABLED:${ms5.snapshot-enabled:false}}") boolean enabled) {
        this.support = support;
        this.internalToken = token != null ? token : "";
        this.enabled = enabled;
    }

    private void requireInternal(String candidate) {
        if (!enabled || internalToken.length() < 24 || candidate == null ||
                !MessageDigest.isEqual(internalToken.getBytes(StandardCharsets.UTF_8),
                        candidate.getBytes(StandardCharsets.UTF_8))) {
            throw new SecurityFault(403, "Operación no autorizada");
        }
    }

    public record Authz(String entityId, String role) {}

    public record PositionRecord(
            String tenantId,
            String creditFamily,
            String creditId,
            String trancheId,
            String commitmentId,
            BigDecimal originalPrincipal,
            BigDecimal outstandingPrincipal,
            BigDecimal overdueMora,
            boolean moraApplicable,
            BigDecimal totalPaid,
            BigDecimal totalRefunded,
            String status,
            long sourceVersion,
            long sourceAsOf
    ) {}

    public record SnapshotResponse(
            String schema,
            long sourceAsOf,
            long watermark,
            List<PositionRecord> positions,
            boolean complete
    ) {
        public SnapshotResponse(String schema, long sourceAsOf, long watermark, List<PositionRecord> positions) {
            this(schema, sourceAsOf, watermark, positions, true);
        }
    }

    @GetMapping("/authz")
    @Transactional
    public Authz authorize(@RequestHeader(value = "X-MeduDHAI-MS5-Token", required = false) String secret) {
        requireInternal(secret);
        var principal = support.access.current();
        support.access.role(principal, "ENTIDAD_ADMIN", "AUDITOR");
        return new Authz(principal.entityId(), principal.role());
    }

    @GetMapping("/snapshot")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public SnapshotResponse snapshot(
            @RequestHeader(value = "X-MeduDHAI-MS5-Token", required = false) String secret,
            @RequestParam(value = "tenantId", required = false) String requestedTenant) {
        requireInternal(secret);
        long asOf = System.currentTimeMillis();
        Instant asOfInstant = Instant.ofEpochMilli(asOf);
        LocalDate asOfDate = asOfInstant.atZone(ZoneOffset.UTC).toLocalDate();

        // Calculate watermark from audit trail
        String watermarkSql = "SELECT COALESCE(MAX(sequence_no), 0) FROM cs_audit_head" +
                (requestedTenant != null ? " WHERE entity_id = ?" : "");
        Long watermark = requestedTenant != null ?
                support.db.queryForObject(watermarkSql, Long.class, requestedTenant) :
                support.db.queryForObject(watermarkSql, Long.class);
        if (watermark == null) watermark = 0L;

        List<PositionRecord> result = new ArrayList<>();

        // -------------------------------------------------------------
        // 1. Traditional Credit Family (cs_servicing_account)
        // -------------------------------------------------------------
        String tradSql = "SELECT a.entity_id, a.credit_id, a.id as account_id, a.status, a.snapshot_json, a.snapshot_hash " +
                "FROM cs_servicing_account a " +
                "WHERE a.status != 'CANCELADO_SIN_DESEMBOLSO' " +
                (requestedTenant != null ? "AND a.entity_id = ? " : "") +
                "ORDER BY a.entity_id, a.credit_id";

        List<Map<String, Object>> tradRows = requestedTenant != null ?
                support.db.queryForList(tradSql, requestedTenant) :
                support.db.queryForList(tradSql);

        for (var row : tradRows) {
            String tenant = (String) row.get("entity_id");
            String creditId = (String) row.get("credit_id");
            String accountId = (String) row.get("account_id");
            String status = (String) row.get("status");

            // Fetch the latest revision if one exists
            List<Map<String, Object>> revRows = support.db.queryForList(
                    "SELECT sequence_no, as_of_date, content_json, content_hash FROM cs_servicing_revision " +
                    "WHERE account_id = ? ORDER BY sequence_no DESC LIMIT 1",
                    accountId);

            BigDecimal origPrincipal;
            BigDecimal currentPrincipal;
            BigDecimal currentMora;
            BigDecimal totalPaid = BigDecimal.ZERO;
            long version;

            if (!revRows.isEmpty()) {
                var rev = revRows.get(0);
                version = ((Number) rev.get("sequence_no")).longValue();
                String contentJson = (String) rev.get("content_json");
                String contentHash = (String) rev.get("content_hash");

                if (contentJson == null || contentJson.isBlank()) {
                    throw new SecurityFault(422, "Revisión de seguimiento inválida: content_json nulo");
                }
                if (!CryptoSupport.hash(contentJson).equals(contentHash)) {
                    throw new SecurityFault(422, "Revisión de seguimiento alterada: hash de contenido no coincide");
                }

                ServicingService.Revision revObj;
                try {
                    revObj = support.json.readValue(contentJson, ServicingService.Revision.class);
                } catch (Exception ex) {
                    throw new SecurityFault(422, "Fallo al deserializar revisión oficial: " + ex.getMessage());
                }
                if (revObj == null || revObj.position() == null) {
                    throw new SecurityFault(422, "Posición de seguimiento corrupta: posición ausente");
                }

                var pos = revObj.position();
                origPrincipal = pos.originalPrincipal() != null ? pos.originalPrincipal() : BigDecimal.ZERO;
                currentPrincipal = pos.principal() != null ? pos.principal() : BigDecimal.ZERO;
                currentMora = pos.lateInterest() != null ? pos.lateInterest() : BigDecimal.ZERO;

                if (pos.appliedPayments() != null) {
                    for (var p : pos.appliedPayments()) {
                        BigDecimal cap = p.capitalApplied() != null ? p.capitalApplied() : BigDecimal.ZERO;
                        BigDecimal intAmt = p.interestApplied() != null ? p.interestApplied() : BigDecimal.ZERO;
                        BigDecimal mora = p.moraApplied() != null ? p.moraApplied() : BigDecimal.ZERO;
                        totalPaid = totalPaid.add(cap).add(intAmt).add(mora);
                    }
                }
            } else {
                // Initial state: credit opened with 0 revisions recorded yet
                String snapshotJson = (String) row.get("snapshot_json");
                String snapshotHash = (String) row.get("snapshot_hash");
                if (snapshotJson == null || snapshotJson.isBlank()) {
                    throw new SecurityFault(422, "Cuenta de seguimiento sin snapshot inicial");
                }
                if (!CryptoSupport.hash(snapshotJson).equals(snapshotHash)) {
                    throw new SecurityFault(422, "Condiciones de seguimiento alteradas: snapshot_hash no coincide");
                }
                ServicingService.Snapshot snap;
                try {
                    snap = support.json.readValue(snapshotJson, ServicingService.Snapshot.class);
                } catch (Exception ex) {
                    throw new SecurityFault(422, "Fallo al deserializar snapshot inicial: " + ex.getMessage());
                }
                if (snap == null || snap.schedule() == null || snap.schedule().terms() == null) {
                    throw new SecurityFault(422, "Snapshot inicial incompleto");
                }
                origPrincipal = snap.schedule().terms().principal();
                currentPrincipal = origPrincipal;
                currentMora = BigDecimal.ZERO;
                totalPaid = BigDecimal.ZERO;
                version = 0L;
            }

            result.add(new PositionRecord(
                    tenant,
                    "TRADITIONAL",
                    creditId,
                    null,
                    null,
                    origPrincipal.setScale(2, RoundingMode.HALF_UP),
                    currentPrincipal.setScale(2, RoundingMode.HALF_UP),
                    currentMora.setScale(2, RoundingMode.HALF_UP),
                    true, // mora is applicable to traditional servicing
                    totalPaid.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    status,
                    version,
                    asOf
            ));
        }

        // -------------------------------------------------------------
        // 2. Conditional Tranche Credit Family (Modelo A)
        // -------------------------------------------------------------
        String condSql = "SELECT c.id as credit_id, c.entity_id, c.tranche_id, c.principal, c.status, c.created_at, " +
                "c.schedule_json, c.schedule_hash, c.effective_date, t.commitment_id, t.status as tranche_status " +
                "FROM cs_conditional_tranche_credit c " +
                "JOIN cs_conditional_disbursement_tranche t ON c.tranche_id = t.id AND c.entity_id = t.entity_id " +
                "WHERE c.status IN ('ACTIVA_SIMULACION', 'CERRADA_POR_PAGO', 'AJUSTADA') " +
                (requestedTenant != null ? "AND c.entity_id = ? " : "") +
                "ORDER BY c.entity_id, c.id";

        List<Map<String, Object>> condRows = requestedTenant != null ?
                support.db.queryForList(condSql, requestedTenant) :
                support.db.queryForList(condSql);

        for (var row : condRows) {
            String tenant = (String) row.get("entity_id");
            String creditId = (String) row.get("credit_id");
            String trancheId = (String) row.get("tranche_id");
            String commitmentId = (String) row.get("commitment_id");
            BigDecimal initialPrincipal = (BigDecimal) row.get("principal");
            String status = (String) row.get("status");

            String trancheStatus = (String) row.get("tranche_status");
            if (!"CONFIRMADO".equals(trancheStatus) && !"DISCREPANCIA".equals(trancheStatus)) {
                throw new SecurityFault(422, "Obligación condicional sin confirmación financiera");
            }

            String scheduleJson = (String) row.get("schedule_json");
            String scheduleHash = (String) row.get("schedule_hash");
            if (scheduleJson == null || scheduleJson.isBlank()) {
                throw new SecurityFault(422, "Obligación condicional sin cronograma");
            }
            if (!CryptoSupport.hash(scheduleJson).equals(scheduleHash)) {
                throw new SecurityFault(422, "Cronograma de tramo condicional alterado: hash no coincide");
            }

            java.sql.Date effDateSql = (java.sql.Date) row.get("effective_date");
            LocalDate effectiveDate = effDateSql != null ? effDateSql.toLocalDate() : asOfDate;
            if (asOfDate.isBefore(effectiveDate)) {
                throw new SecurityFault(422, "El tramo no estaba originado en la fecha consultada");
            }

            FinancialEngine.Schedule schedule;
            try {
                schedule = support.json.readValue(scheduleJson, FinancialEngine.Schedule.class);
            } catch (Exception ex) {
                throw new SecurityFault(422, "Fallo al deserializar cronograma condicional: " + ex.getMessage());
            }

            var adjustments = new ArrayList<ServicingEngine.Adjustment>();
            List<Map<String, Object>> adjRows = support.db.queryForList(
                    "SELECT id, delta, value_date, reversal_of, sequence_no FROM cs_conditional_tranche_adjustment " +
                    "WHERE credit_id = ? AND entity_id = ? AND value_date <= ? ORDER BY value_date, sequence_no",
                    creditId, tenant, java.sql.Date.valueOf(asOfDate));
            BigDecimal netRefunds = BigDecimal.ZERO;
            for (var a : adjRows) {
                BigDecimal d = (BigDecimal) a.get("delta");
                String revOf = (String) a.get("reversal_of");
                adjustments.add(new ServicingEngine.Adjustment(
                        (String) a.get("id"),
                        d,
                        ((java.sql.Date) a.get("value_date")).toLocalDate(),
                        revOf,
                        ((Number) a.get("sequence_no")).longValue()
                ));
                if (d != null) {
                    if (d.signum() < 0) {
                        netRefunds = netRefunds.add(d.abs());
                    } else if (revOf != null && d.signum() > 0) {
                        netRefunds = netRefunds.subtract(d);
                    }
                }
            }
            if (netRefunds.signum() < 0) {
                netRefunds = BigDecimal.ZERO;
            }

            var payments = new ArrayList<ServicingEngine.Payment>();
            List<Map<String, Object>> payRows = support.db.queryForList(
                    "SELECT id, amount, value_date, sequence_no FROM cs_conditional_tranche_payment " +
                    "WHERE credit_id = ? AND entity_id = ? AND value_date <= ? ORDER BY value_date, sequence_no",
                    creditId, tenant, java.sql.Date.valueOf(asOfDate));
            BigDecimal totalPaid = BigDecimal.ZERO;
            for (var p : payRows) {
                BigDecimal amt = (BigDecimal) p.get("amount");
                payments.add(new ServicingEngine.Payment(
                        (String) p.get("id"),
                        amt,
                        ((java.sql.Date) p.get("value_date")).toLocalDate(),
                        "PREPAGO_PLAZO",
                        ((Number) p.get("sequence_no")).longValue()
                ));
                if (amt != null) {
                    totalPaid = totalPaid.add(amt);
                }
            }

            ServicingEngine.Position pos;
            try {
                pos = ServicingEngine.calculateWithPayments(schedule, adjustments, payments, BigDecimal.ZERO, asOfDate);
            } catch (Exception ex) {
                throw new SecurityFault(422, "Error al calcular posición condicional con ServicingEngine: " + ex.getMessage());
            }
            if (pos == null) {
                throw new SecurityFault(422, "Posición condicional nula retornada por ServicingEngine");
            }

            BigDecimal origPrincipal = pos.originalPrincipal() != null ? pos.originalPrincipal() : initialPrincipal;
            BigDecimal outstanding = pos.principal() != null ? pos.principal() : BigDecimal.ZERO;
            long version = payments.size() + adjustments.size() + 1L;

            result.add(new PositionRecord(
                    tenant,
                    "CONDITIONAL_TRANCHE",
                    creditId,
                    trancheId,
                    commitmentId,
                    origPrincipal.setScale(2, RoundingMode.HALF_UP),
                    outstanding.setScale(2, RoundingMode.HALF_UP),
                    null, // Overdue mora is NOT defined/applicable in conditional tranches
                    false, // moraApplicable = false
                    totalPaid.setScale(2, RoundingMode.HALF_UP),
                    netRefunds.setScale(2, RoundingMode.HALF_UP),
                    status,
                    version,
                    asOf
            ));
        }

        return new SnapshotResponse(
                "ms5.financial.snapshot.v1",
                asOf,
                watermark,
                Collections.unmodifiableList(result),
                true
        );
    }
}
