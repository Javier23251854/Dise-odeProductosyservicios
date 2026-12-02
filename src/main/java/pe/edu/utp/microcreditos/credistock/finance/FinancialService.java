package pe.edu.utp.microcreditos.credistock.finance;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;

@Service
@Transactional
public class FinancialService {
  private final CommercialSupport s;

  public FinancialService(CommercialSupport s) {
    this.s = s;
  }

  public FinancialEngine.Schedule preview(FinancialEngine.Terms terms) {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "COMERCIO", "AUDITOR");
    return FinancialEngine.simulate(terms);
  }

  public Map<String, Object> create(FinancialRequests.Simulation request) {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "COMERCIO");
    s.commerce(i, request.commerceId(), true);
    s.activeCommerce(i, request.commerceId());
    // The request key is unique per entity, not per commerce. Serialize
    // creation across all its commerces before checking/claiming the key.
    s.one("select id from cs_entity where id=? and active=true for update", i.entityId());
    s.one(
        "select id from cs_commerce where id=? and entity_id=? for update",
        request.commerceId(),
        i.entityId());
    var terms = FinancialEngine.normalize(request.terms());
    var normalized =
        new FinancialRequests.Simulation(
            request.commerceId(), request.intentId(), request.requestKey(), terms);
    String hash = s.hash(normalized);
    var previous =
        s.db.queryForList(
            "select id,request_hash from cs_fin_simulation where entity_id=? and request_key=?",
            i.entityId(),
            request.requestKey());
    if (!previous.isEmpty()) {
      require(
          hash.equals(previous.getFirst().get("request_hash")),
          "Clave reutilizada con otros datos");
      return view(i, (String) previous.getFirst().get("id"));
    }
    if (request.intentId() != null) {
      var intent =
          s.one(
              "select * from cs_financing_intent where id=? and entity_id=?",
              request.intentId(),
              i.entityId());
      var order =
          s.one(
              "select * from cs_commercial_order where id=? and entity_id=?",
              intent.get("order_id"),
              i.entityId());
      require(
          order.get("commerce_id").equals(request.commerceId())
              && number(order, "current_revision") == number(intent, "revision"),
          "Solicitud y comercio/revisión no coinciden");
      require(
          decimal(intent, "amount").compareTo(terms.principal()) == 0,
          "El capital debe coincidir con la solicitud de financiamiento");
    }
    var result = FinancialEngine.simulate(terms);
    String id = id(), resultJson = s.encode(result);
    s.db.update(
        "insert into cs_fin_simulation values(?,?,?,?,?,?,?,?,?,?,?,?,?)",
        id,
        i.entityId(),
        request.commerceId(),
        request.intentId(),
        FinancialEngine.POLICY,
        "SIMULACION",
        request.requestKey(),
        hash,
        s.encode(terms),
        resultJson,
        CryptoSupport.hash(resultJson),
        i.accountId(),
        now());
    s.audit.append(i.entityId(), i.accountId(), "FIN_SIMULATION", id);
    return view(i, id);
  }

  Map<String, Object> row(Identity i, String id) {
    var row = s.one("select * from cs_fin_simulation where id=? and entity_id=?", id, i.entityId());
    s.commerce(i, (String) row.get("commerce_id"), !i.role().equals("AUDITOR"));
    require(
        CryptoSupport.hash((String) row.get("result_json")).equals(row.get("result_hash")),
        "Cronograma alterado: integridad inválida");
    var result = s.json.readValue((String) row.get("result_json"), FinancialEngine.Schedule.class);
    require(
        FinancialEngine.POLICY.equals(row.get("policy_id"))
            && FinancialEngine.POLICY.equals(result.policyId())
            && s.encode(result.terms()).equals(row.get("input_json")),
        "Política o condiciones inconsistentes");
    return row;
  }

  public List<Map<String, Object>> list() {
    var i = s.access.current();
    return s.lower(
        s.db.queryForList(
            "select f.id,f.commerce_id,f.intent_id,f.policy_id,f.mode,f.created_at from"
                + " cs_fin_simulation f join cs_commerce c on c.id=f.commerce_id where"
                + " f.entity_id=?"
                + (i.role().equals("COMERCIO") ? " and c.owner_account=?" : "")
                + " order by f.created_at desc limit 200",
            i.role().equals("COMERCIO")
                ? new Object[] {i.entityId(), i.accountId()}
                : new Object[] {i.entityId()}));
  }

  public Map<String, Object> get(String id) {
    return view(s.access.current(), id);
  }

  Map<String, Object> view(Identity i, String id) {
    var r = row(i, id);
    var out = new LinkedHashMap<String, Object>();
    for (String k : List.of("id", "commerce_id", "intent_id", "mode", "created_at", "result_hash"))
      out.put(k, r.get(k));
    out.put("schedule", s.json.readTree((String) r.get("result_json")));
    out.put(
        "bookId",
        s
            .db
            .queryForList(
                "select id from cs_fin_book where simulation_id=? and entity_id=?",
                id,
                i.entityId())
            .stream()
            .map(x -> x.get("id"))
            .findFirst()
            .orElse(null));
    return out;
  }

  public FinancialContracts.Liquidation liquidation(String id, int paidThrough, LocalDate date) {
    var r = row(s.access.current(), id);
    return FinancialContracts.liquidate(
        s.json.readValue((String) r.get("result_json"), FinancialEngine.Schedule.class),
        paidThrough,
        date);
  }
}
