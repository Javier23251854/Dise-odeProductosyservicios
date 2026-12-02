package pe.edu.utp.microcreditos.credistock.risk;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/**
 * Normalised representation of an observed commercial history event.
 */
public record CommercialHistoryEvent(
    String id,
    String eventType,
    LocalDate eventDate,
    BigDecimal amount,
    String currency,
    String nature,
    String externalId
) {
  public static CommercialHistoryEvent fromMap(Map<String, Object> map) {
    if (map == null) return null;
    String id = map.get("id") != null ? map.get("id").toString() : null;
    String eventType = map.get("event_type") != null ? map.get("event_type").toString()
        : (map.get("eventType") != null ? map.get("eventType").toString() : null);

    LocalDate eventDate = null;
    Object dateObj = map.get("event_date") != null ? map.get("event_date") : map.get("eventDate");
    if (dateObj instanceof LocalDate ld) {
      eventDate = ld;
    } else if (dateObj instanceof java.sql.Date sd) {
      eventDate = sd.toLocalDate();
    } else if (dateObj != null) {
      eventDate = LocalDate.parse(dateObj.toString());
    }

    BigDecimal amount = BigDecimal.ZERO;
    Object amtObj = map.get("amount");
    if (amtObj instanceof BigDecimal bd) {
      amount = bd;
    } else if (amtObj instanceof Number n) {
      amount = new BigDecimal(n.toString());
    } else if (amtObj != null) {
      amount = new BigDecimal(amtObj.toString());
    }

    String currency = map.get("currency") != null ? map.get("currency").toString() : "PEN";
    String nature = map.get("nature") != null ? map.get("nature").toString() : null;
    String externalId = map.get("external_id") != null ? map.get("external_id").toString()
        : (map.get("externalId") != null ? map.get("externalId").toString() : null);

    return new CommercialHistoryEvent(id, eventType, eventDate, amount, currency, nature, externalId);
  }
}
