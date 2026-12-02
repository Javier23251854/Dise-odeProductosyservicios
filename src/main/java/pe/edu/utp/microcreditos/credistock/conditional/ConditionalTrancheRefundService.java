package pe.edu.utp.microcreditos.credistock.conditional;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.math.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import pe.edu.utp.microcreditos.credistock.servicing.ServicingEngine;

/**
 * C2.1: Post-disbursement return dispute, supplier refund note, simulated bank refund, and debt adjustment.
 * Distinguishes the four distinct events and guarantees no double counting of exposure or principal.
 */
@Service
@Transactional
public class ConditionalTrancheRefundService {
  public static final String POLICY = "CS-CONDITIONAL-REFUND-SIM-1";
  private final CommercialSupport s;
  private final ConditionalCommitmentService commitments;
  private final ConditionalTrancheCreditService credits;

  public ConditionalTrancheRefundService(CommercialSupport s,
      ConditionalCommitmentService commitments,
      ConditionalTrancheCreditService credits) {
    this.s = s;
    this.commitments = commitments;
    this.credits = credits;
  }

  /**
   * Event 1: Post-disbursement physical return / commercial dispute.
   * Linked to a funded tranche line. Cannot exceed live outstanding principal.
   */
  public Map<String, Object> openDispute(String creditId, ConditionalRequests.TrancheDispute cmd) {
    Identity i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "COMERCIO");
    var cr = s.one("select * from cs_conditional_tranche_credit where id=? and entity_id=? for update", creditId, i.entityId());
    var t = s.one("select * from cs_conditional_disbursement_tranche where id=? and entity_id=?", cr.get("tranche_id"), i.entityId());
    var c = commitments.locked(i, (String) t.get("commitment_id"));
    if ("COMERCIO".equals(i.role())) {
      var owner = s.commerce(i, (String) c.get("commerce_id"), false).get("owner_account");
      require(i.accountId().equals(owner), "Solo el titular del crédito abre disputa posterior");
    }
    require("CONFIRMADO".equals(t.get("status")) || "DISCREPANCIA".equals(t.get("status")),
        "Solo tramos desembolsados admiten disputa posterior");
    var old = s.db.queryForList("select * from cs_conditional_tranche_dispute where entity_id=? and request_key=?", i.entityId(), cmd.requestKey());
    if (!old.isEmpty()) {
      require(s.hash(cmd).equals(old.getFirst().get("request_hash")), "Clave de disputa reutilizada");
      return s.lower(old.getFirst());
    }
    var alloc = s.one("select * from cs_conditional_funding_allocation where id=? and entity_id=?", t.get("allocation_id"), i.entityId());
    var goodsEvent = s.one("select * from cs_conditional_goods_event where id=? and entity_id=?", alloc.get("goods_event_id"), i.entityId());
    int lineNo = ((Number) goodsEvent.get("line_no")).intValue();
    require(cmd.line() == lineNo, "La línea en disputa no corresponde al tramo financiado");
    BigDecimal allocQty = decimal(alloc, "quantity");
    BigDecimal disputeQty = cmd.quantity().setScale(3, RoundingMode.UNNECESSARY);
    require(disputeQty.signum() > 0 && disputeQty.compareTo(allocQty) <= 0,
        "Cantidad en disputa excede lo financiado en el tramo");
    BigDecimal disputeAmount = cmd.amount().setScale(2, RoundingMode.UNNECESSARY);
    require(disputeAmount.signum() > 0 && disputeAmount.compareTo(decimal(t, "amount")) <= 0,
        "Monto en disputa excede el tramo financiado");

    var pos = credits.position(creditId, today());
    ServicingEngine.Position state = (ServicingEngine.Position) pos.get("position");
    require(disputeAmount.compareTo(state.principal()) <= 0,
        "Monto en disputa supera el capital vivo pendiente del tramo");
    BigDecimal activeDisputes = s.db.queryForObject(
        "select coalesce(sum(amount),0) from cs_conditional_tranche_dispute where credit_id=? and entity_id=? and status in ('ABIERTA','NOTA_REGISTRADA','REINTEGRO_EN_PROCESO')",
        BigDecimal.class, creditId, i.entityId());
    require(activeDisputes.add(disputeAmount).compareTo(state.principal()) <= 0,
        "Disputas activas superan el capital vivo disponible");

    String disputeId = id();
    String caseId = (String) goodsEvent.get("case_id");
    s.db.update(
        "insert into cs_conditional_tranche_dispute(id,entity_id,commitment_id,case_id,line_no,tranche_id,credit_id,quantity,amount,reason,status,request_key,request_hash,actor_id,created_at) values(?,?,?,?,?,?,?,?,?,?,'ABIERTA',?,?,?,?)",
        disputeId, i.entityId(), c.get("id"), caseId, lineNo, t.get("id"), creditId, disputeQty, disputeAmount, cmd.reason(), cmd.requestKey(), s.hash(cmd), i.accountId(), now());
    s.db.update("update cs_conditional_goods_case set status='DISPUTA' where id=? and entity_id=? and status in ('CONFORME_TOTAL','RECEPCION_PARCIAL')", caseId, i.entityId());
    s.audit.append(i.entityId(), i.accountId(), "CONDITIONAL_TRANCHE_DISPUTE_OPENED", disputeId);
    return s.lower(s.one("select * from cs_conditional_tranche_dispute where id=? and entity_id=?", disputeId, i.entityId()));
  }

  /**
   * Event 2: Supplier refund note / credit note acknowledging the return.
   */
  public Map<String, Object> registerSupplierRefund(String disputeId, ConditionalRequests.SupplierRefund cmd) {
    Identity i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "COMERCIO");
    var d = s.one("select * from cs_conditional_tranche_dispute where id=? and entity_id=? for update", disputeId, i.entityId());
    var c = commitments.locked(i, (String) d.get("commitment_id"));
    if ("COMERCIO".equals(i.role())) {
      require(s.operator(i, (String) c.get("supplier_id")), "Solo el proveedor emite nota de reintegro");
    }
    require("ABIERTA".equals(d.get("status")), "La disputa no está abierta para registro de reintegro");
    var old = s.db.queryForList("select * from cs_conditional_supplier_refund where entity_id=? and request_key=?", i.entityId(), cmd.requestKey());
    if (!old.isEmpty()) {
      require(s.hash(cmd).equals(old.getFirst().get("request_hash")), "Clave de reintegro reutilizada");
      return s.lower(old.getFirst());
    }
    BigDecimal amount = cmd.amount().setScale(2, RoundingMode.UNNECESSARY);
    require(amount.signum() > 0 && amount.compareTo(decimal(d, "amount")) <= 0,
        "El reintegro del proveedor no puede superar la disputa");
    String noteId = id();
    s.db.update(
        "insert into cs_conditional_supplier_refund(id,entity_id,dispute_id,amount,reference,status,request_key,request_hash,actor_id,created_at) values(?,?,?,?,?,'REGISTRADA',?,?,?,?)",
        noteId, i.entityId(), disputeId, amount, cmd.reference(), cmd.requestKey(), s.hash(cmd), i.accountId(), now());
    s.db.update("update cs_conditional_tranche_dispute set status='NOTA_REGISTRADA' where id=? and entity_id=?", disputeId, i.entityId());
    s.audit.append(i.entityId(), i.accountId(), "CONDITIONAL_SUPPLIER_REFUND_REGISTERED", noteId);
    return s.lower(s.one("select * from cs_conditional_supplier_refund where id=? and entity_id=?", noteId, i.entityId()));
  }

  /**
   * Event 3: Institutional authorization and dispatch to simulated refund banking operation.
   * Mandate required. Creates PENDIENTE simulated refund. NO debt reduction yet.
   */
  public Map<String, Object> dispatchRefund(String refundNoteId, ConditionalRequests.Command cmd) {
    Identity i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN");
    s.access.strong(i);
    var note = s.one("select * from cs_conditional_supplier_refund where id=? and entity_id=? for update", refundNoteId, i.entityId());
    require("REGISTRADA".equals(note.get("status")), "Nota de reintegro no está pendiente de autorización");
    var d = s.one("select * from cs_conditional_tranche_dispute where id=? and entity_id=? for update", note.get("dispute_id"), i.entityId());
    var t = s.one("select * from cs_conditional_disbursement_tranche where id=? and entity_id=?", d.get("tranche_id"), i.entityId());
    commitments.locked(i, (String) d.get("commitment_id"));
    var m = s.one("select * from cs_risk_mandate where entity_id=? and account_id=? for update", i.entityId(), i.accountId());
    require(!today().isAfter(((java.sql.Date) m.get("valid_until")).toLocalDate())
        && decimal(m, "ceiling").compareTo(decimal(note, "amount")) >= 0,
        "Mandato institucional insuficiente o vencido");
    var existing = s.db.queryForList("select * from cs_conditional_tranche_refund_outbox where refund_note_id=? and entity_id=?", refundNoteId, i.entityId());
    if (!existing.isEmpty()) {
      return s.lower(existing.getFirst());
    }
    String outboxId = id();
    String instructionKey = "SIM-REFUND-" + outboxId;
    String externalRef = "SIMREF-" + outboxId;
    Map<String, Object> payloadMap = new LinkedHashMap<>();
    payloadMap.put("policy", POLICY);
    payloadMap.put("disputeId", d.get("id"));
    payloadMap.put("creditId", d.get("credit_id"));
    payloadMap.put("trancheId", t.get("id"));
    payloadMap.put("amount", note.get("amount"));
    payloadMap.put("reference", note.get("reference"));
    String json = s.encode(payloadMap);
    String hash = CryptoSupport.hash(json);

    s.db.update(
        "insert into cs_conditional_tranche_refund_outbox(id,entity_id,refund_note_id,dispute_id,tranche_id,credit_id,instruction_key,amount,payload_json,payload_hash,status,external_ref,authorized_by,version,created_at) values(?,?,?,?,?,?,?,?,?,?,'EN_PROCESO',?,?,0,?)",
        outboxId, i.entityId(), refundNoteId, d.get("id"), t.get("id"), d.get("credit_id"), instructionKey, decimal(note, "amount"), json, hash, externalRef, i.accountId(), now());
    s.db.update(
        "insert into cs_conditional_sim_bank_refund(instruction_key,entity_id,payload_json,payload_hash,external_ref,status,version) values(?,?,?,?,?,'PENDIENTE',0)",
        instructionKey, i.entityId(), json, hash, externalRef);
    s.db.update("update cs_conditional_supplier_refund set status='AUTORIZADA' where id=? and entity_id=?", refundNoteId, i.entityId());
    s.db.update("update cs_conditional_tranche_dispute set status='REINTEGRO_EN_PROCESO' where id=? and entity_id=?", d.get("id"), i.entityId());
    s.audit.append(i.entityId(), i.accountId(), "CONDITIONAL_TRANCHE_REFUND_DISPATCHED", outboxId);
    return s.lower(s.one("select * from cs_conditional_tranche_refund_outbox where id=? and entity_id=?", outboxId, i.entityId()));
  }

  /**
   * Event 3b & Event 4: Bank receipt reconciliation and atomic debt adjustment upon confirmation.
   */
  public Map<String, Object> receiveRefund(String outboxId, ConditionalRequests.SimulatedRefundReceipt receipt) {
    Identity i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN");
    s.access.strong(i);
    require(receipt.eventId() != null && receipt.eventId().matches("SIM-[A-Za-z0-9_-]{8,75}"),
        "Evento bancario sintético inválido");
    var o = s.one("select * from cs_conditional_tranche_refund_outbox where id=? and entity_id=? for update", outboxId, i.entityId());
    var bank = s.one("select * from cs_conditional_sim_bank_refund where instruction_key=? and entity_id=? for update", o.get("instruction_key"), i.entityId());
    var d = s.one("select * from cs_conditional_tranche_dispute where id=? and entity_id=? for update", o.get("dispute_id"), i.entityId());
    var cr = s.one("select * from cs_conditional_tranche_credit where id=? and entity_id=? for update", o.get("credit_id"), i.entityId());
    commitments.locked(i, (String) d.get("commitment_id"));

    String reqHash = s.hash(receipt);
    var previous = s.db.queryForList("select receipt_hash from cs_conditional_tranche_refund_inbox where entity_id=? and event_id=?", i.entityId(), receipt.eventId());
    if (!previous.isEmpty()) {
      require(reqHash.equals(previous.getFirst().get("receipt_hash")), "Evento repetido con otros datos");
      return s.lower(o);
    }
    require(receipt.externalRef().equals(bank.get("external_ref")) && receipt.externalRef().equals(o.get("external_ref")),
        "Referencia de banco no coincide");
    s.db.update("insert into cs_conditional_tranche_refund_inbox(entity_id,event_id,outbox_id,receipt_json,receipt_hash,received_at) values(?,?,?,?,?,?)",
        i.entityId(), receipt.eventId(), outboxId, s.encode(receipt), reqHash, now());

    String old = (String) bank.get("status");
    String next = receipt.outcome().name();

    if (!"PENDIENTE".equals(old) && "PENDIENTE".equals(next)) {
      return s.lower(o);
    }
    if (!"PENDIENTE".equals(old) && !old.equals(next)) {
      s.db.update("update cs_conditional_tranche_refund_outbox set status='DISCREPANCIA',version=version+1 where id=? and entity_id=?", outboxId, i.entityId());
      return s.lower(s.one("select * from cs_conditional_tranche_refund_outbox where id=? and entity_id=?", outboxId, i.entityId()));
    }

    if ("PENDIENTE".equals(next)) {
      if (!Set.of("CONFIRMADO", "RECHAZADO", "DISCREPANCIA").contains(o.get("status"))) {
        s.db.update("update cs_conditional_tranche_refund_outbox set status='INCIERTO',version=version+1 where id=?", outboxId);
      }
    } else if ("RECHAZADO".equals(next) && !"RECHAZADO".equals(old)) {
      require(Set.of("EN_PROCESO", "INCIERTO").contains(o.get("status")), "Reintegro bloqueado para rechazo");
      s.db.update("update cs_conditional_tranche_refund_outbox set status='RECHAZADO',version=version+1 where id=?", outboxId);
      s.db.update("update cs_conditional_sim_bank_refund set status='RECHAZADO',version=version+1 where instruction_key=?", o.get("instruction_key"));
      s.db.update("update cs_conditional_supplier_refund set status='RECHAZADA' where id=?", o.get("refund_note_id"));
      s.db.update("update cs_conditional_tranche_dispute set status='ABIERTA' where id=?", d.get("id"));
    } else if ("CONFIRMADO".equals(next) && !"CONFIRMADO".equals(old)) {
      require(Set.of("EN_PROCESO", "INCIERTO").contains(o.get("status")), "Reintegro bloqueado para confirmación");
      s.db.update("update cs_conditional_tranche_refund_outbox set status='CONFIRMADO',version=version+1 where id=?", outboxId);
      s.db.update("update cs_conditional_sim_bank_refund set status='CONFIRMADO',version=version+1 where instruction_key=?", o.get("instruction_key"));
      s.db.update("update cs_conditional_supplier_refund set status='PROCESADA' where id=?", o.get("refund_note_id"));
      s.db.update("update cs_conditional_tranche_dispute set status='AJUSTADA' where id=?", d.get("id"));

      // Event 4: Apply debt adjustment to cs_conditional_tranche_credit
      long seq = s.db.queryForObject(
          "select count(*) from cs_conditional_tranche_adjustment where credit_id=? and entity_id=?",
          Long.class, cr.get("id"), i.entityId()) + 1;
      BigDecimal refundAmount = decimal(o, "amount");
      BigDecimal delta = refundAmount.negate();
      LocalDate valueDate = today();
      String adjustmentId = id();
      String entryHash = s.hash(List.of(cr.get("id"), adjustmentId, seq, delta, valueDate, i.accountId(), o.get("id")));

      s.db.update(
          "insert into cs_conditional_tranche_adjustment(id,entity_id,credit_id,dispute_id,refund_outbox_id,sequence_no,delta,value_date,reversal_of,reason,actor_id,created_at,entry_hash) values(?,?,?,?,?,?,?,?,null,?,?,?,?)",
          adjustmentId, i.entityId(), cr.get("id"), d.get("id"), outboxId, seq, delta, java.sql.Date.valueOf(valueDate), d.get("reason"), i.accountId(), now(), entryHash);

      // Recalculate position
      var pos = credits.position((String) cr.get("id"), valueDate);
      ServicingEngine.Position state = (ServicingEngine.Position) pos.get("position");
      if (state.principal().signum() == 0) {
        String nextStatus = (state.earnedInterest().signum() == 0 && state.lateInterest().signum() == 0)
            ? "CERRADA_POR_PAGO" : "AJUSTADA";
        s.db.update("update cs_conditional_tranche_credit set status=? where id=? and entity_id=?", nextStatus, cr.get("id"), i.entityId());
      }

      // Reconcile exposure without double counting
      s.db.update(
          "insert into cs_conditional_exposure_event(id,entity_id,commitment_id,tranche_id,kind,amount,request_key,request_hash,created_at) values(?,?,?,?,?,?,?,?,?)",
          id(), i.entityId(), d.get("commitment_id"), d.get("tranche_id"), "LIBERADO", refundAmount, "adj-" + adjustmentId, entryHash, now());

      s.audit.append(i.entityId(), i.accountId(), "CONDITIONAL_TRANCHE_ADJUSTMENT_APPLIED", adjustmentId);
    }

    s.audit.append(i.entityId(), i.accountId(), "CONDITIONAL_TRANCHE_REFUND_RECEIPT_SIMULATED", outboxId);
    return s.lower(s.one("select * from cs_conditional_tranche_refund_outbox where id=? and entity_id=?", outboxId, i.entityId()));
  }

  private void requireReadableCredit(Identity i, String creditId) {
    var credit = s.one("select tranche_id from cs_conditional_tranche_credit where id=? and entity_id=?", creditId, i.entityId());
    var tranche = s.one("select commitment_id from cs_conditional_disbursement_tranche where id=? and entity_id=?",
        credit.get("tranche_id"), i.entityId());
    commitments.scope(i, (String) tranche.get("commitment_id"));
  }

  public Map<String, Object> supplierRefund(String disputeId) {
    Identity i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "AUDITOR", "COMERCIO");
    var dispute = s.one("select credit_id from cs_conditional_tranche_dispute where id=? and entity_id=?",
        disputeId, i.entityId());
    requireReadableCredit(i, (String) dispute.get("credit_id"));
    var notes = s.db.queryForList("select * from cs_conditional_supplier_refund where dispute_id=? and entity_id=?",
        disputeId, i.entityId());
    return notes.isEmpty() ? Map.of() : s.lower(notes.getFirst());
  }

  public Map<String, Object> refundOutbox(String refundNoteId) {
    Identity i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "AUDITOR", "COMERCIO");
    var note = s.one("select dispute_id from cs_conditional_supplier_refund where id=? and entity_id=?",
        refundNoteId, i.entityId());
    // Authorize by the underlying credit, not by possession of a note identifier.
    supplierRefund((String) note.get("dispute_id"));
    var outboxes = s.db.queryForList("select * from cs_conditional_tranche_refund_outbox where refund_note_id=? and entity_id=?",
        refundNoteId, i.entityId());
    // Commercial users may see state but must never receive simulated bank receipt metadata.
    if (outboxes.isEmpty()) return Map.of();
    var state = s.lower(outboxes.getFirst());
    if ("COMERCIO".equals(i.role())) {
      return Map.of("id", state.get("id"), "status", state.get("status"));
    }
    return state;
  }

  public List<Map<String, Object>> disputes(String creditId) {
    Identity i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "AUDITOR", "COMERCIO");
    requireReadableCredit(i, creditId);
    return s.lower(s.db.queryForList("select * from cs_conditional_tranche_dispute where credit_id=? and entity_id=? order by created_at", creditId, i.entityId()));
  }

  public List<Map<String, Object>> adjustments(String creditId) {
    Identity i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "AUDITOR", "COMERCIO");
    requireReadableCredit(i, creditId);
    // Supplier operators can track refund status, not the borrower's debt ledger.
    if ("COMERCIO".equals(i.role())) {
      var credit = s.one("select tranche_id from cs_conditional_tranche_credit where id=? and entity_id=?", creditId, i.entityId());
      var tranche = s.one("select commitment_id from cs_conditional_disbursement_tranche where id=? and entity_id=?", credit.get("tranche_id"), i.entityId());
      var commitment = s.one("select commerce_id from cs_conditional_commitment where id=? and entity_id=?", tranche.get("commitment_id"), i.entityId());
      var owner = s.commerce(i, (String) commitment.get("commerce_id"), false).get("owner_account");
      require(i.accountId().equals(owner), "Solo titular o entidad puede consultar ajustes de deuda");
    }
    return s.lower(s.db.queryForList("select * from cs_conditional_tranche_adjustment where credit_id=? and entity_id=? order by sequence_no", creditId, i.entityId()));
  }
}
