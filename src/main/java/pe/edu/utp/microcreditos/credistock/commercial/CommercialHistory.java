package pe.edu.utp.microcreditos.credistock.commercial;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialRequests.*;
import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;

@Service
@Transactional
public class CommercialHistory {
  private final CommercialSupport s;

  public CommercialHistory(CommercialSupport s) {
    this.s = s;
  }

  private Map<String, Object> source(Identity i, String id, boolean writing) {
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "COMERCIO");
    var row =
        s.one(
            "select * from cs_data_source where id=? and entity_id=?"
                + (writing ? " for update" : ""),
            id,
            i.entityId());
    if (!Set.of("ENTIDAD_ADMIN", "ANALISTA").contains(i.role())
        && !s.operator(i, (String) row.get("supplier_id"))) throw SecurityFault.denied();
    if (writing) {
      require(Boolean.TRUE.equals(row.get("active")), "Fuente suspendida");
      require(
          !today().isBefore(((java.sql.Date) row.get("valid_from")).toLocalDate())
              && !today().isAfter(((java.sql.Date) row.get("valid_until")).toLocalDate()),
          "Permiso de importación fuera de vigencia");
    }
    return row;
  }

  public Map<String, Object> createSource(Source r) {
    s.requireFixtureFlow();
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN");
    s.access.strong(i);
    s.supplier(i, r.supplierId(), false);
    synthetic(r.name());
    safeRef(r.permissionRef());
    require(!r.validUntil().isBefore(r.validFrom()), "Vigencia de autorización inválida");
    var distinct = new TreeSet<>(r.commerceIds());
    for (String commerce : distinct) s.commerce(i, commerce, false);
    String id = id();
    s.db.update(
        "insert into cs_data_source values(?,?,?,?,?,?,?,?,true)",
        id,
        i.entityId(),
        r.supplierId(),
        r.name(),
        r.nature(),
        r.permissionRef(),
        r.validFrom(),
        r.validUntil());
    for (String commerce : distinct)
      s.db.update("insert into cs_source_commerce values(?,?,?)", id, commerce, i.entityId());
    s.audit.append(i.entityId(), i.accountId(), "DATA_SOURCE_AUTHORIZED", id);
    return s.lower(source(i, id, false));
  }

  public List<Map<String, Object>> sources() {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "COMERCIO");
    String sql = "select * from cs_data_source d where d.entity_id=?";
    var rows =
        Set.of("ENTIDAD_ADMIN", "ANALISTA").contains(i.role())
            ? s.db.queryForList(sql, i.entityId())
            : s.db.queryForList(
                sql
                    + " and exists(select 1 from cs_supplier_operator x where"
                    + " x.supplier_id=d.supplier_id and x.account_id=? and x.active=true)",
                i.entityId(),
                i.accountId());
    List<Map<String, Object>> result = new ArrayList<>();
    for (var row : rows) {
      var view = s.lower(row);
      view.put(
          "commerce_ids",
          s.db.query(
              "select commerce_id from cs_source_commerce where source_id=? order by commerce_id",
              (r, n) -> r.getString(1),
              row.get("id")));
      result.add(view);
    }
    return result;
  }

  public void suspendSource(String id) {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN");
    s.access.strong(i);
    source(i, id, false);
    s.one("select id from cs_data_source where id=? and entity_id=? for update", id, i.entityId());
    s.db.update("update cs_data_source set active=false where id=?", id);
    s.audit.append(i.entityId(), i.accountId(), "DATA_SOURCE_SUSPENDED", id);
  }

  public Map<String, Object> ingest(String sourceId, Import request) {
    s.requireFixtureFlow();
    var i = s.access.current();
    var source = source(i, sourceId, true);
    String hash = s.hash(List.of(sourceId, request.rows()));
    var old =
        s.db.queryForList(
            "select * from cs_import_batch where entity_id=? and request_key=?",
            i.entityId(),
            request.requestKey());
    if (!old.isEmpty()) {
      require(
          old.getFirst().get("request_hash").equals(hash),
          "Clave de carga usada con otro contenido");
      return batch((String) old.getFirst().get("id"));
    }
    String batch = id();
    s.db.update(
        "insert into cs_import_batch values(?,?,?,?,?,?,?,?,?,?,?)",
        batch,
        i.entityId(),
        sourceId,
        request.requestKey(),
        hash,
        now(),
        i.accountId(),
        0,
        0,
        0,
        0);
    int valid = 0, incomplete = 0, rejected = 0, duplicate = 0, n = 0;
    for (var row : request.rows()) {
      List<String> issues = new ArrayList<>();
      String status = "VALIDO";
      if (blank(row.commerceId())) issues.add("FALTA_COMERCIO");
      if (blank(row.externalId())) issues.add("FALTA_REFERENCIA");
      if (blank(row.type())) issues.add("FALTA_TIPO");
      if (blank(row.date())) issues.add("FALTA_FECHA");
      if (row.amount() == null) issues.add("FALTA_IMPORTE");
      if (blank(row.currency())) issues.add("FALTA_MONEDA");
      if (!issues.isEmpty()) status = "INCOMPLETO";
      LocalDate date = null;
      if (status.equals("VALIDO")) {
        if (!row.externalId().matches("[A-Za-z0-9_-]{1,80}")) issues.add("REFERENCIA_INVALIDA");
        if (!"PEN".equals(row.currency())) issues.add("MONEDA_NO_ADMITIDA");
        if (s.db.queryForObject(
                "select count(*) from cs_source_commerce where source_id=? and commerce_id=? and"
                    + " entity_id=?",
                Integer.class,
                sourceId,
                row.commerceId(),
                i.entityId())
            == 0) issues.add("COMERCIO_NO_AUTORIZADO");
        try {
          date = LocalDate.parse(row.date());
          if (date.isAfter(today()) || date.isBefore(LocalDate.of(2000, 1, 1)))
            issues.add("FECHA_FUERA_DE_RANGO");
        } catch (java.time.format.DateTimeParseException ex) {
          issues.add("FECHA_INVALIDA");
        }
        Set<String> types =
            switch ((String) source.get("nature")) {
              case "COMPRAS_OBSERVADAS" -> Set.of("COMPRA", "DEVOLUCION", "ANULACION");
              case "VENTAS_DECLARADAS" -> Set.of("VENTA");
              default -> Set.of("CAJA");
            };
        if (!types.contains(row.type())) issues.add("TIPO_NO_CORRESPONDE_A_FUENTE");
        if (!row.type().equals("CAJA") && row.amount().signum() <= 0)
          issues.add("IMPORTE_NO_POSITIVO");
        if (row.originalExternalId() != null
            && !Set.of("DEVOLUCION", "ANULACION").contains(row.type()))
          issues.add("ORIGINAL_NO_APLICA");
        if (!issues.isEmpty()) status = "RECHAZADO";
      }
      String payload = s.encode(row), rowHash = s.hash(row);
      if (status.equals("VALIDO")) {
        var existing =
            s.db.queryForList(
                "select payload_hash from cs_history_event where source_id=? and external_id=?",
                sourceId,
                row.externalId());
        if (!existing.isEmpty()) {
          status =
              existing.getFirst().get("payload_hash").equals(rowHash) ? "DUPLICADO" : "RECHAZADO";
          issues.add(
              status.equals("DUPLICADO")
                  ? "MISMO_HECHO_Y_CONTENIDO"
                  : "REFERENCIA_CON_OTRO_CONTENIDO");
        }
      }
      if (status.equals("VALIDO") && Set.of("DEVOLUCION", "ANULACION").contains(row.type())) {
        if (blank(row.originalExternalId())) {
          status = "INCOMPLETO";
          issues.add("FALTA_ORIGINAL");
        } else {
          var originals =
              s.db.queryForList(
                  "select * from cs_history_event where source_id=? and external_id=? and"
                      + " commerce_id=? and event_type='COMPRA'",
                  sourceId,
                  row.originalExternalId(),
                  row.commerceId());
          if (originals.isEmpty()) {
            status = "INCOMPLETO";
            issues.add("ORIGINAL_NO_ENCONTRADO");
          } else {
            var original = originals.getFirst();
            BigDecimal reversed =
                s.db.queryForObject(
                    "select coalesce(sum(amount),0) from cs_history_event where source_id=? and"
                        + " original_external_id=? and commerce_id=?",
                    BigDecimal.class,
                    sourceId,
                    row.originalExternalId(),
                    row.commerceId());
            BigDecimal remaining = decimal(original, "amount").subtract(reversed);
            if (date.isBefore(((java.sql.Date) original.get("event_date")).toLocalDate())
                || row.amount().compareTo(remaining) > 0
                || (row.type().equals("ANULACION") && row.amount().compareTo(remaining) != 0)) {
              status = "RECHAZADO";
              issues.add("AJUSTE_INCONSISTENTE_CON_ORIGINAL");
            }
          }
        }
      }
      switch (status) {
        case "VALIDO" -> {
          s.db.update(
              "insert into cs_history_event values(?,?,?,?,?,?,?,?,?,?,?,?)",
              id(),
              i.entityId(),
              sourceId,
              row.commerceId(),
              row.externalId(),
              row.type(),
              date,
              row.amount(),
              row.currency(),
              row.originalExternalId(),
              rowHash,
              batch);
          valid++;
        }
        case "INCOMPLETO" -> incomplete++;
        case "DUPLICADO" -> duplicate++;
        default -> rejected++;
      }
      s.db.update(
          "insert into cs_import_row values(?,?,?,?,?)",
          batch,
          ++n,
          status,
          String.join(",", issues),
          payload);
    }
    s.db.update(
        "update cs_import_batch set"
            + " valid_count=?,incomplete_count=?,rejected_count=?,duplicate_count=? where id=?",
        valid,
        incomplete,
        rejected,
        duplicate,
        batch);
    s.audit.append(i.entityId(), i.accountId(), "HISTORY_IMPORTED", batch);
    return batch(batch);
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }

  public Map<String, Object> batch(String id) {
    var i = s.access.current();
    var r = s.one("select * from cs_import_batch where id=? and entity_id=?", id, i.entityId());
    source(i, (String) r.get("source_id"), false);
    var view = s.lower(r);
    view.put(
        "rows",
        s.lower(
            s.db.queryForList(
                "select row_no,status,issues,payload_json from cs_import_row where batch_id=? order"
                    + " by row_no",
                id)));
    return view;
  }

  public Map<String, Object> history(String commerce, LocalDate from, LocalDate until) {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "COMERCIO");
    s.commerce(i, commerce, true);
    require(
        !until.isBefore(from) && java.time.temporal.ChronoUnit.DAYS.between(from, until) <= 366,
        "Consulte hasta 366 días");
    var rows =
        s.db.queryForList(
            "select"
                + " h.id,h.source_id,h.external_id,h.event_type,h.event_date,h.amount,h.currency,h.original_external_id,h.batch_id,d.nature,d.display_name"
                + " as source_name,d.permission_ref from cs_history_event h join cs_data_source d"
                + " on d.id=h.source_id where h.entity_id=? and h.commerce_id=? and h.event_date>=?"
                + " and h.event_date<=? order by h.event_date,h.id",
            i.entityId(),
            commerce,
            from,
            until);
    BigDecimal purchases = BigDecimal.ZERO,
        returns = BigDecimal.ZERO,
        cancelled = BigDecimal.ZERO,
        sales = BigDecimal.ZERO;
    List<Map<String, Object>> cash = new ArrayList<>();
    for (var row : rows) {
      switch ((String) row.get("event_type")) {
        case "COMPRA" -> purchases = purchases.add(decimal(row, "amount"));
        case "DEVOLUCION" -> returns = returns.add(decimal(row, "amount"));
        case "ANULACION" -> cancelled = cancelled.add(decimal(row, "amount"));
        case "VENTA" -> sales = sales.add(decimal(row, "amount"));
        default -> cash.add(s.lower(row));
      }
    }
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("commerceId", commerce);
    result.put("from", from);
    result.put("until", until);
    result.put("observedPurchasesGross", money(purchases));
    result.put("returnsInWindow", money(returns));
    result.put("cancellationsInWindow", money(cancelled));
    result.put("observedNetMovement", money(purchases.subtract(returns).subtract(cancelled)));
    result.put("declaredSales", money(sales));
    result.put("cashEstimates", cash);
    result.put("events", s.lower(rows));
    result.put(
        "coverage",
        "Solo hechos aceptados en la ventana; no acredita cobertura completa. Ajustes pueden"
            + " referirse a compras anteriores.");
    result.put("missingCashIsNotZero", true);
    s.audit.append(i.entityId(), i.accountId(), "HISTORY_READ", commerce);
    return result;
  }
}
