package pe.edu.utp.microcreditos.credistock.commercial;

import java.math.BigDecimal;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.SecurityFault;
import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

@Service
public class ReplenishmentService {
    private final CommercialSupport s;
    public ReplenishmentService(CommercialSupport s) { this.s = s; }

    private static void reference(String value) {
        if (value == null || value.isBlank() || value.length() > 36 ||
                !value.equals(value.strip()) || value.chars().anyMatch(Character::isISOControl))
            throw new SecurityFault(400, "Referencia comercial inválida");
    }

    /** Manual planning quantity in base units, not an algorithm, offer or reservation. */
    @Transactional
    public Map<String, Object> suggest(String commerceId, String supplierId, String productId, BigDecimal qty) {
        s.requireFixtureFlow();
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA");
        reference(commerceId);
        reference(supplierId);
        reference(productId);
        if (qty == null || qty.signum() <= 0 || qty.scale() > 3 ||
                (long) qty.precision() - qty.scale() > 15)
            throw new SecurityFault(400, "Cantidad de reposición inválida");

        s.commerce(i, commerceId, false);
        s.activeCommerce(i, commerceId);
        require(s.db.queryForObject(
            "select count(*) from cs_commerce c join cs_account a on a.id=c.owner_account join cs_person p on p.id=a.person_id where c.id=? and c.entity_id=? and p.synthetic=true",
            Integer.class, commerceId, i.entityId()) == 1, "Titular sintético requerido");
        s.supplier(i, supplierId, true);
        var product = s.one(
            "select base_unit,valid_until from cs_catalog_item where id=? and entity_id=? and supplier_id=? for update",
            productId, i.entityId(), supplierId);
        require(number(product, "valid_until") > now(), "Catálogo fuera de vigencia");
        String unit = (String) product.get("base_unit");
        require("NIU".equals(unit) || "KGM".equals(unit), "Unidad base no reconocida");
        if ("NIU".equals(unit) && qty.stripTrailingZeros().scale() > 0)
            throw new SecurityFault(400, "Unidades físicas enteras");

        String id = id();
        s.db.update("insert into cs_replenishment_suggestion (id, entity_id, commerce_id, supplier_id, product_id, suggested_quantity, reason, created_at) values (?,?,?,?,?,?,?,?)",
            id, i.entityId(), commerceId, supplierId, productId, qty, "SIM-SUGERENCIA-MANUAL", now());
        s.audit.append(i.entityId(), i.accountId(), "REPLENISHMENT_SUGGESTED", id);
        return Map.of("suggestionId", id, "quantity", qty, "baseUnit", unit,
            "provenance", "LAB_MANUAL", "simulation", true, "reservesStock", false);
    }
}
