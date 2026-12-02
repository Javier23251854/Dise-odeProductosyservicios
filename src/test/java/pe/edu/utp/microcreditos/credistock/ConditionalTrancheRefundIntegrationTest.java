package pe.edu.utp.microcreditos.credistock;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.today;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import pe.edu.utp.microcreditos.credistock.conditional.*;
import pe.edu.utp.microcreditos.credistock.finance.FinancialEngine;
import pe.edu.utp.microcreditos.credistock.risk.RiskCapacity;
import pe.edu.utp.microcreditos.credistock.servicing.ServicingEngine;

@SpringBootTest
class ConditionalTrancheRefundIntegrationTest {
  @Autowired JdbcTemplate db;
  @Autowired CommercialSupport s;
  @Autowired ConditionalCommitmentService commitments;
  @Autowired ConditionalGoodsService goods;
  @Autowired ConditionalFundingService funding;
  @Autowired ConditionalTrancheBankService bank;
  @Autowired ConditionalTrancheCreditService credits;
  @Autowired ConditionalTrancheRefundService refunds;
  @Autowired ConditionalReadService reads;
  @Autowired RiskCapacity capacity;
  @Autowired PlatformTransactionManager manager;
  @Autowired FieldCipher cipher;

  String entity, admin, shop, provider, commerce, supplier, pool, line, product;

  @BeforeEach
  void setup() {
    String x = UUID.randomUUID().toString().substring(0, 8);
    entity = "ent-" + x;
    admin = "adm-" + x;
    shop = "shp-" + x;
    provider = "prv-" + x;
    commerce = "com-" + x;
    supplier = "sup-" + x;
    pool = "pol-" + x;
    line = "lin-" + x;
    product = "prd-" + x;

    new TransactionTemplate(manager).executeWithoutResult(tx -> {
      db.update("insert into cs_entity values(?,?,true)", entity, "Entidad Test " + x);
      db.update("insert into cs_audit_head values(?,0,?)", entity, "0".repeat(64));
      account(admin, "ENTIDAD_ADMIN");
      account(shop, "COMERCIO");
      account(provider, "COMERCIO");
      createSession(admin);
      createSession(shop);
      createSession(provider);

      db.update("insert into cs_commerce (id, entity_id, owner_account, synthetic) values(?,?,?,true)", commerce, entity, shop);
      db.update("insert into cs_supplier values(?,?,?,?,?,?,?,?,?,0,?,0,?)",
          supplier, entity, "Proveedor " + x, "RUC-" + x, "CONV-" + x,
          today().minusYears(1), today().plusYears(1),
          "DEV-" + x, "HABILITADO", "bank-" + x, "SEED-" + x);
      db.update("insert into cs_supplier_account values(?,?,?,?,?,?,?)",
          "bank-" + x, supplier, entity, "RUC-" + x,
          cipher.encrypt(entity, "bank-" + x, "supplier_account", "CTA-PROV-1"),
          "PEN", System.currentTimeMillis());
      db.update("insert into cs_supplier_operator values(?,?,?,true)", supplier, entity, provider);
      db.update("insert into cs_catalog_item values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
          product, entity, supplier, "ITEM-" + x, "Bolsa Cemento", "NIU", "UNIDAD",
          BigDecimal.ONE, new BigDecimal("400.00"), BigDecimal.ZERO, BigDecimal.ZERO,
          true, new BigDecimal("100.000"), System.currentTimeMillis() + 86400000L, 0L);
      db.update("insert into cs_risk_pool values(?,?,?,?,true,0)", pool, entity, "Pool-" + x, new BigDecimal("50000.00"));
      db.update("insert into cs_risk_line values(?,?,?,?,?,true,0)", line, entity, pool, commerce, new BigDecimal("20000.00"));
      db.update("insert into cs_risk_mandate values(?,?,?,?,?)",
          entity, admin, new BigDecimal("50000.00"), java.sql.Date.valueOf(today().plusYears(1)), "MANDATO-TEST");
    });
  }

  void account(String id, String role) {
    db.update("insert into cs_person values(?,true)", "p-" + id);
    db.update("insert into cs_account(id,person_id,username,password_hash,active,mfa_enabled,mfa_last_step,failures,locked_until,recovery_expires) values(?,?,?,'h',true,false,0,0,0,0)",
        id, "p-" + id, id);
    db.update("insert into cs_membership values(?,?,?,true)", id, entity, role);
  }

  void createSession(String actor) {
    long now = System.currentTimeMillis();
    String sid = "ses-" + UUID.randomUUID().toString().substring(0, 8);
    db.update("insert into cs_session values(?,?,?,false,?,?)",
        sid, actor, entity, now + 86400000L, now + 86400000L);
  }

  <T> T as(String actor, String role, Supplier<T> action) {
    var session = db.queryForMap(
        "select id,stepup_until from cs_session where account_id=? and entity_id=? order by expires_at desc limit 1",
        actor, entity);
    var principal = new Identity(actor, entity, (String) session.get("id"), role,
        ((Number) session.get("stepup_until")).longValue());
    var context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    var prior = SecurityContextHolder.getContext();
    try {
      SecurityContextHolder.setContext(context);
      return action.get();
    } finally {
      SecurityContextHolder.setContext(prior);
    }
  }

  void as(String actor, String role, Runnable action) {
    as(actor, role, () -> { action.run(); return null; });
  }

  record SetupFixture(String commitmentId, String caseId, String tranche1Id, String credit1Id, String tranche2Id, String credit2Id) {}

  SetupFixture setupTwoTranches() {
    String intentId = UUID.randomUUID().toString();
    String orderId = UUID.randomUUID().toString();
    String evalId = UUID.randomUUID().toString();
    String resId = UUID.randomUUID().toString();
    long now = System.currentTimeMillis();

    // 1. Commercial order with 10 units @ 400 = S/ 4,000
    Map<String, Object> lineItem = Map.of(
        "productId", product, "lineNo", 1, "baseUnit", "NIU", "baseQuantity", new BigDecimal("10.000"),
        "unitPrice", new BigDecimal("400.00"), "subtotal", new BigDecimal("4000.00"),
        "taxTotal", BigDecimal.ZERO, "grossTotal", new BigDecimal("4000.00"),
        "eligibleTotal", new BigDecimal("4000.00"));
    String snap = s.encode(Map.of("lines", List.of(lineItem)));

    String snapHash = CryptoSupport.hash(snap);
    db.update("insert into cs_commercial_order(id, entity_id, commerce_id, supplier_id, current_revision, status, created_by, created_at, create_key, create_hash) values(?,?,?,?,1,'CONFIRMADO',?,?,?,?)",
        orderId, entity, commerce, supplier, admin, now, "ORD-" + orderId.substring(0, 8), snapHash);
    db.update("insert into cs_order_revision(order_id, revision, entity_id, supplier_version, account_id, commerce_version, declared_contribution, shipping, total, eligible_total, policy_id, snapshot_json, created_at, hold_until) values(?,1,?,0,?,0,0,0,?,?,?,?,?,-1)",
        orderId, entity, admin, new BigDecimal("4000.00"), new BigDecimal("4000.00"), "CS-ORDER-SIM-1", snap, now);
    db.update("insert into cs_order_line(order_id, revision, line_no, product_id, quantity, base_quantity, net, tax, total, eligible_total) values(?,1,1,?,?,?,?,?,?,?)",
        orderId, product, new BigDecimal("10.000"), new BigDecimal("10.000"), new BigDecimal("4000.00"), BigDecimal.ZERO, new BigDecimal("4000.00"), new BigDecimal("4000.00"));
    db.update("insert into cs_stock_hold(order_id, revision, product_id, quantity_base, expires_at, status) values(?,1,?,?,?,?)",
        orderId, product, new BigDecimal("10.000"), now + 86400000L, "ACTIVA");

    // 2. Schedule for S/ 4,000 (two equal payments 30d, 60d)
    var terms = new FinancialEngine.Terms("PEN", new BigDecimal("4000.00"), BigDecimal.ZERO,
        today(), List.of(today().plusDays(30), today().plusDays(60)),
        BigDecimal.ZERO, BigDecimal.ZERO);
    var sched = FinancialEngine.simulate(terms);
    String schedJson = s.encode(sched);
    String schedHash = CryptoSupport.hash(schedJson);

    String simId = UUID.randomUUID().toString();
    db.update("insert into cs_financing_intent(id, entity_id, order_id, revision, amount, policy_id, request_key, request_hash, status, created_at) values(?,?,?,1,?,'POLICY',?,?,?,?)",
        intentId, entity, orderId, new BigDecimal("4000.00"), "rk-" + intentId.substring(0, 8), "rh", "CREADA", now);
    db.update("insert into cs_fin_simulation(id, entity_id, commerce_id, intent_id, policy_id, mode, request_key, request_hash, input_json, result_json, result_hash, created_by, created_at) values(?,?,?,?,?,'SIMULACION',?,?,?,?,?,?,?)",
        simId, entity, commerce, intentId, FinancialEngine.POLICY, "sk-" + intentId.substring(0, 8), "sh", s.encode(terms), schedJson, schedHash, admin, now);
    db.update("insert into cs_risk_evaluation(id, entity_id, commerce_id, line_id, intent_id, simulation_id, policy_id, mode, request_key, request_hash, snapshot_json, snapshot_hash, result_json, status, version, created_by, created_at) values(?,?,?,?,?,?,?,'SIMULACION',?,?,?,?,?,'APROBADA_SIMULACION',0,?,?)",
        evalId, entity, commerce, line, intentId, simId, "CS-EVAL-SIM-2", "ek-" + evalId.substring(0, 8), "h", "{}", "sh", "{}", admin, now);
    db.update("insert into cs_risk_reservation(id, entity_id, line_id, intent_id, evaluation_id, amount, expires_at, status, version, created_at) values(?,?,?,?,?,?,?,'RESERVADA',1,?)",
        resId, entity, line, intentId, evalId, new BigDecimal("4000.00"), now + 7L * 86400000L, now);

    // 3. Commitment VIGENTE
    String commId = UUID.randomUUID().toString();
    var sup = s.one("select current_account_id from cs_supplier where id=? and entity_id=?", supplier, entity);
    String bankAccId = (String) sup.get("current_account_id");
    var bankAcc = s.one("select * from cs_supplier_account where id=? and entity_id=?", bankAccId, entity);

    Map<String, Object> contractTerms = new LinkedHashMap<>();
    contractTerms.put("trancheSchedulePolicy", ConditionalTrancheCreditService.SCHEDULE_POLICY);
    contractTerms.put("schedule", sched);
    contractTerms.put("orderSnapshot", snap);
    contractTerms.put("accountId", bankAccId);
    contractTerms.put("accountDigest", s.hash(s.lower(bankAcc)));
    String contractJson = s.encode(contractTerms);

    db.update("insert into cs_conditional_commitment(id, entity_id, evaluation_id, reservation_id, order_id, order_revision, commerce_id, supplier_id, policy_id, currency, approved_cap, contract_json, contract_hash, status, expires_at, version, request_key, request_hash, created_by, created_at) values(?,?,?,?,?,1,?,?,'CS-CONDITIONAL-SIM-1','PEN',?,?,?,'VIGENTE',?,0,?,?,?,?)",
        commId, entity, evalId, resId, orderId, commerce, supplier, new BigDecimal("4000.00"), contractJson, CryptoSupport.hash(contractJson),
        now + 7L * 86400000L, "rk-" + commId, "rh-" + commId, admin, now);

    // 4. Open Goods Case & Physical Events (Dispatch 10 units, Accept 10 units)
    var gCase = as(shop, "COMERCIO", () -> goods.open(commId, new ConditionalRequests.GoodsOpen("open-" + intentId)));
    String caseId = (String) gCase.get("id");

    as(provider, "COMERCIO", () -> goods.movement(caseId, new ConditionalRequests.GoodsMovement(0, 1, ConditionalRequests.MovementKind.DESPACHO,
        new BigDecimal("10.000"), "SIM-DISPATCH-1", "disp-" + intentId)));

    as(shop, "COMERCIO", () -> goods.movement(caseId, new ConditionalRequests.GoodsMovement(1, 1, ConditionalRequests.MovementKind.ACEPTACION,
        new BigDecimal("10.000"), "SIM-ACCEPT-1", "accept-" + intentId)));

    String acceptEventId = db.queryForObject(
        "select id from cs_conditional_goods_event where case_id=? and kind='ACEPTACION' order by sequence_no desc limit 1",
        String.class, caseId);

    // 5. Tranche 1: allocate 5 units (S/ 2,000), authorize, send, confirm
    var tranche1 = as(admin, "ENTIDAD_ADMIN", () -> funding.allocate(commId, new ConditionalRequests.Allocate(acceptEventId, new BigDecimal("5.000"), 0, "alloc-1-" + intentId)));
    String t1Id = (String) tranche1.get("id");
    as(admin, "ENTIDAD_ADMIN", () -> bank.authorize(t1Id, new ConditionalRequests.TrancheCommand(0, "t1-auth-" + intentId)));
    as(admin, "ENTIDAD_ADMIN", () -> bank.dispatch(t1Id, new ConditionalRequests.TrancheCommand(1, "t1-send-" + intentId)));
    as(admin, "ENTIDAD_ADMIN", () -> bank.receive(t1Id, new ConditionalRequests.SimulatedBankReceipt("SIM-T1-" + t1Id, ConditionalRequests.SimulatedBankOutcome.CONFIRMADO, "SIMBANK-" + t1Id)));
    String cr1Id = db.queryForObject("select id from cs_conditional_tranche_credit where tranche_id=?", String.class, t1Id);

    // 6. Tranche 2: allocate remaining 5 units (S/ 2,000), authorize, send, confirm
    long commVer = ((Number) db.queryForMap("select version from cs_conditional_commitment where id=?", commId).get("version")).longValue();
    var tranche2 = as(admin, "ENTIDAD_ADMIN", () -> funding.allocate(commId, new ConditionalRequests.Allocate(acceptEventId, new BigDecimal("5.000"), commVer, "alloc-2-" + intentId)));
    String t2Id = (String) tranche2.get("id");
    as(admin, "ENTIDAD_ADMIN", () -> bank.authorize(t2Id, new ConditionalRequests.TrancheCommand(0, "t2-auth-" + intentId)));
    as(admin, "ENTIDAD_ADMIN", () -> bank.dispatch(t2Id, new ConditionalRequests.TrancheCommand(1, "t2-send-" + intentId)));
    as(admin, "ENTIDAD_ADMIN", () -> bank.receive(t2Id, new ConditionalRequests.SimulatedBankReceipt("SIM-T2-" + t2Id, ConditionalRequests.SimulatedBankOutcome.CONFIRMADO, "SIMBANK-" + t2Id)));
    String cr2Id = db.queryForObject("select id from cs_conditional_tranche_credit where tranche_id=?", String.class, t2Id);

    return new SetupFixture(commId, caseId, t1Id, cr1Id, t2Id, cr2Id);
  }

  @Test
  void cicloCompletoCuatroEventosReintegroYAjusteDeuda() {
    SetupFixture fix = setupTwoTranches();

    // Verify initial positions: each tranche has principal S/ 2,000
    var p1 = as(shop, "COMERCIO", () -> credits.position(fix.credit1Id(), today()));
    var p2 = as(shop, "COMERCIO", () -> credits.position(fix.credit2Id(), today()));
    assertEquals(new BigDecimal("2000.00"), ((ServicingEngine.Position) p1.get("position")).principal());
    assertEquals(new BigDecimal("2000.00"), ((ServicingEngine.Position) p2.get("position")).principal());

    // Partial payment of S/ 500 on Tranche 1
    var paid1 = as(shop, "COMERCIO", () -> credits.pay(fix.credit1Id(), new ConditionalRequests.TranchePayment(0, new BigDecimal("500.00"), "pay-t1-1")));
    assertEquals(new BigDecimal("1500.00"), ((ServicingEngine.Position) paid1.get("position")).principal());

    // EVENT 1: Post-disbursement return dispute on Tranche 2 (2 units, S/ 800)
    // Negative test 1: quantity > allocated quantity (5) fails
    assertThrows(SecurityFault.class, () ->
        as(shop, "COMERCIO", () -> refunds.openDispute(fix.credit2Id(), new ConditionalRequests.TrancheDispute(1, new BigDecimal("6.000"), new BigDecimal("800.00"), "Mercadería rota", "disp-fail-qty"))));
    // Negative test 2: amount > live principal (2000) fails
    assertThrows(SecurityFault.class, () ->
        as(shop, "COMERCIO", () -> refunds.openDispute(fix.credit2Id(), new ConditionalRequests.TrancheDispute(1, new BigDecimal("2.000"), new BigDecimal("2500.00"), "Mercadería rota", "disp-fail-amt"))));

    // Successful dispute opening
    var dispute = as(shop, "COMERCIO", () -> refunds.openDispute(fix.credit2Id(),
        new ConditionalRequests.TrancheDispute(1, new BigDecimal("2.000"), new BigDecimal("800.00"), "2 bolsas rotas al abrir", "disp-t2-1")));
    String disputeId = (String) dispute.get("id");
    assertEquals("ABIERTA", dispute.get("status"));
    assertEquals(new BigDecimal("800.00"), new BigDecimal(dispute.get("amount").toString()));

    // Goods case transitioned to DISPUTA
    var gCase = as(shop, "COMERCIO", () -> goods.get(fix.caseId()));
    assertEquals("DISPUTA", gCase.get("status"));

    // Idempotent retry returns same dispute
    var disputeRetry = as(shop, "COMERCIO", () -> refunds.openDispute(fix.credit2Id(),
        new ConditionalRequests.TrancheDispute(1, new BigDecimal("2.000"), new BigDecimal("800.00"), "2 bolsas rotas al abrir", "disp-t2-1")));
    assertEquals(disputeId, disputeRetry.get("id"));

    // EVENT 2: Supplier refund note / credit note
    // Negative test: note amount > dispute amount fails
    assertThrows(SecurityFault.class, () ->
        as(provider, "COMERCIO", () -> refunds.registerSupplierRefund(disputeId, new ConditionalRequests.SupplierRefund(new BigDecimal("900.00"), "NC-999", "note-fail"))));

    var note = as(provider, "COMERCIO", () -> refunds.registerSupplierRefund(disputeId,
        new ConditionalRequests.SupplierRefund(new BigDecimal("800.00"), "NC-PROV-001", "note-t2-1")));
    String noteId = (String) note.get("id");
    assertEquals("REGISTRADA", note.get("status"));

    // Dispute transitioned to NOTA_REGISTRADA
    var dispAfterNote = as(shop, "COMERCIO", () -> refunds.disputes(fix.credit2Id())).getFirst();
    assertEquals("NOTA_REGISTRADA", dispAfterNote.get("status"));

    // EVENT 3: Institutional authorization and dispatch to simulated refund operation
    var outbox = as(admin, "ENTIDAD_ADMIN", () -> refunds.dispatchRefund(noteId, new ConditionalRequests.Command(0, "disp-ref-t2-1")));
    String outboxId = (String) outbox.get("id");
    assertEquals("EN_PROCESO", outbox.get("status"));

    // Check simulated bank operation is PENDIENTE
    String bankStatus = db.queryForObject(
        "select status from cs_conditional_sim_bank_refund where instruction_key=?",
        String.class, outbox.get("instruction_key"));
    assertEquals("PENDIENTE", bankStatus);

    // Prior to bank confirmation, NO debt adjustment has occurred!
    var p2BeforeConf = as(shop, "COMERCIO", () -> credits.position(fix.credit2Id(), today()));
    assertEquals(new BigDecimal("2000.00"), ((ServicingEngine.Position) p2BeforeConf.get("position")).principal(),
        "El principal no debe reducirse antes de la confirmación bancaria");

    // Bank receipt with PENDIENTE: marks outbox INCIERTO, no debt adjustment
    as(admin, "ENTIDAD_ADMIN", () -> refunds.receiveRefund(outboxId, new ConditionalRequests.SimulatedRefundReceipt(
        "SIM-REF-PEND-" + outboxId, ConditionalRequests.SimulatedBankOutcome.PENDIENTE, (String) outbox.get("external_ref"))));
    var p2AfterPend = as(shop, "COMERCIO", () -> credits.position(fix.credit2Id(), today()));
    assertEquals(new BigDecimal("2000.00"), ((ServicingEngine.Position) p2AfterPend.get("position")).principal());

    // EVENT 3b & 4: Bank receipt with CONFIRMADO
    var receipt = as(admin, "ENTIDAD_ADMIN", () -> refunds.receiveRefund(outboxId, new ConditionalRequests.SimulatedRefundReceipt(
        "SIM-REF-CONF-" + outboxId, ConditionalRequests.SimulatedBankOutcome.CONFIRMADO, (String) outbox.get("external_ref"))));
    assertEquals("CONFIRMADO", receipt.get("status"));

    // Check supplier refund is PROCESADA, dispute is AJUSTADA
    assertEquals("PROCESADA", db.queryForObject("select status from cs_conditional_supplier_refund where id=?", String.class, noteId));
    assertEquals("AJUSTADA", db.queryForObject("select status from cs_conditional_tranche_dispute where id=?", String.class, disputeId));

    // EVENT 4 VERIFICATION: cs_conditional_tranche_adjustment applied
    var adjustments = as(shop, "COMERCIO", () -> refunds.adjustments(fix.credit2Id()));
    assertEquals(1, adjustments.size());
    var adj = adjustments.getFirst();
    assertEquals(new BigDecimal("-800.00"), new BigDecimal(adj.get("delta").toString()));
    assertEquals(1L, ((Number) adj.get("sequence_no")).longValue());

    // Position of Tranche 2 recalculates with exact debt reduction
    var p2AfterAdj = as(shop, "COMERCIO", () -> credits.position(fix.credit2Id(), today()));
    ServicingEngine.Position pos2 = (ServicingEngine.Position) p2AfterAdj.get("position");
    assertEquals(new BigDecimal("1200.00"), pos2.principal(), "Capital vivo debe ser S/ 1,200 tras ajuste de S/ 800");

    // Aggregate balances reconciliation (C2.2):
    // Tranche 1 live principal: S/ 1,500
    // Tranche 2 live principal: S/ 1,200
    // Total live debt = S/ 2,700
    var p1Final = as(shop, "COMERCIO", () -> credits.position(fix.credit1Id(), today()));
    BigDecimal totalLiveDebt = ((ServicingEngine.Position) p1Final.get("position")).principal()
        .add(((ServicingEngine.Position) p2AfterAdj.get("position")).principal());
    assertEquals(new BigDecimal("2700.00"), totalLiveDebt, "Deuda total viva debe ser exactamente S/ 2,700");

    // Risk capacity reconciliation: no double-counting with cs_risk_reservation
    BigDecimal committedPool = db.queryForObject(
        "select coalesce(sum(r.amount - coalesce((select sum(x.amount) from cs_conditional_exposure_event x "
        + "join cs_conditional_commitment c on c.id=x.commitment_id and c.entity_id=x.entity_id "
        + "where c.reservation_id=r.id and x.kind='LIBERADO'),0)),0) "
        + "from cs_risk_reservation r join cs_risk_line l on l.id=r.line_id where l.pool_id=?",
        BigDecimal.class, pool);
    // Reservation was S/ 4,000; refunded S/ 800 was released via exposure event LIBERADO
    // Committed exposure = S/ 4,000 - S/ 800 = S/ 3,200
    assertEquals(new BigDecimal("3200.00"), committedPool, "Exposición neta del fondo reconciliada");

    // Read summary reflects liveDebt accurately
    var summary = as(admin, "ENTIDAD_ADMIN", () -> reads.summary(fix.commitmentId()));
    assertEquals(new BigDecimal("4000.00"), summary.get("fundedConfirmed"));
    assertEquals(new BigDecimal("800.00"), summary.get("refunded"));
    assertEquals(new BigDecimal("3200.00"), summary.get("liveDebt"));

    // Closing commitment remainder does NOT cancel confirmed credits
    assertNotNull(as(shop, "COMERCIO", () -> credits.position(fix.credit1Id(), today())));
    assertNotNull(as(shop, "COMERCIO", () -> credits.position(fix.credit2Id(), today())));
  }

  @Test
  void rechazoBancarioYDiscrepanciaNoAlteranCapital() {
    SetupFixture fix = setupTwoTranches();

    var dispute = as(shop, "COMERCIO", () -> refunds.openDispute(fix.credit2Id(),
        new ConditionalRequests.TrancheDispute(1, new BigDecimal("1.000"), new BigDecimal("400.00"), "Bolsa dañada", "disp-rej-1")));
    String disputeId = (String) dispute.get("id");

    var note = as(provider, "COMERCIO", () -> refunds.registerSupplierRefund(disputeId,
        new ConditionalRequests.SupplierRefund(new BigDecimal("400.00"), "NC-REJ-001", "note-rej-1")));

    var outbox = as(admin, "ENTIDAD_ADMIN", () -> refunds.dispatchRefund((String) note.get("id"), new ConditionalRequests.Command(0, "cmd-rej-1")));
    String outboxId = (String) outbox.get("id");

    // Bank responds RECHAZADO
    as(admin, "ENTIDAD_ADMIN", () -> refunds.receiveRefund(outboxId, new ConditionalRequests.SimulatedRefundReceipt(
        "SIM-REF-REJ-" + outboxId, ConditionalRequests.SimulatedBankOutcome.RECHAZADO, (String) outbox.get("external_ref"))));

    // Check status transitions: outbox is RECHAZADO, dispute reverts to ABIERTA
    assertEquals("RECHAZADO", db.queryForObject("select status from cs_conditional_tranche_refund_outbox where id=?", String.class, outboxId));
    assertEquals("ABIERTA", db.queryForObject("select status from cs_conditional_tranche_dispute where id=?", String.class, disputeId));

    // ZERO adjustments created!
    assertEquals(0, as(shop, "COMERCIO", () -> refunds.adjustments(fix.credit2Id())).size());
    // Tranche principal remains untouched
    var pos = as(shop, "COMERCIO", () -> credits.position(fix.credit2Id(), today()));
    assertEquals(new BigDecimal("2000.00"), ((ServicingEngine.Position) pos.get("position")).principal());
  }
}
