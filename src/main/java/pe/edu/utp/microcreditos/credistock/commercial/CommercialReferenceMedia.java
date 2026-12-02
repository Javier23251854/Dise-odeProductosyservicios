package pe.edu.utp.microcreditos.credistock.commercial;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.SecurityFault;

/** Authenticated reference media only; no filesystem access, network retrieval or mutation. */
@Service
public class CommercialReferenceMedia {
  private final CommercialSupport s;
  private final CommercialReferenceCatalog catalog;
  public CommercialReferenceMedia(CommercialSupport s, CommercialReferenceCatalog catalog) {
    this.s=s; this.catalog=catalog;
  }

  // AccessContext.current locks the account/session with SELECT FOR UPDATE.
  // PostgreSQL forbids those locks in a read-only transaction. This GET still
  // performs no DML: retain the lock until the authenticated read completes.
  @Transactional
  public ResponseEntity<byte[]> read(String kind,String target,String variant) {
    if (catalog.snapshot()==null)throw SecurityFault.missing();
    if (!Set.of("COMPANY","PRODUCT","LISTING").contains(kind)
        || !target.matches("[A-Za-z0-9_.-]{1,80}") || !Set.of("thumb","full").contains(variant))
      throw SecurityFault.missing();
    String column = variant.equals("thumb") ? "thumbnail_sha" : "asset_sha";
    var rows=s.db.query("select a.sha256,a.mime,a.byte_size,a.bytes from cs_catalog_media_assignment m"
        +" join cs_catalog_media_asset a on a.sha256=m."+column
        +" where m.revision=? and m.target_kind=? and m.target_id=? and m.review_status='REVIEWED'",
        (rs,n)->new Asset(rs.getString(1),rs.getString(2),rs.getInt(3),rs.getBytes(4)),
        CommercialReferenceCatalog.REVISION,kind,target);
    if(rows.size()!=1)throw SecurityFault.missing();
    var a=rows.getFirst();
    if(a.bytes()==null || a.bytes().length!=a.size() || a.size()<1 || a.size()>5242880
        || !Set.of("image/png","image/jpeg","image/webp").contains(a.mime())
        || !a.sha().equals(digest(a.bytes())))
      throw new SecurityFault(503,"Integridad del medio no confirmada");
    return ResponseEntity.ok().contentType(MediaType.parseMediaType(a.mime()))
        .contentLength(a.size()).cacheControl(CacheControl.noStore())
        .header("X-Content-Type-Options","nosniff").eTag(a.sha()).body(a.bytes());
  }
  static String digest(byte[] bytes) {
    try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
    catch(NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
  }
  private record Asset(String sha,String mime,int size,byte[] bytes) {}
}
