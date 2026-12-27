package com.tomato.live.payments;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.api.ApiException;
import com.tomato.live.api.Requests;
import com.tomato.live.tracking.TrackingHub;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;

@Service
public class PaymentService {
    private final JdbcTemplate db; private final ObjectMapper mapper; private final TrackingHub hub; private final byte[] secret;
    public PaymentService(JdbcTemplate db,ObjectMapper mapper,TrackingHub hub,@Value("${app.webhook-secret}") String secret){this.db=db;this.mapper=mapper;this.hub=hub;this.secret=secret.getBytes(StandardCharsets.UTF_8);}
    @Transactional public Map<String,Object> receive(String signature,byte[] raw) {
        if(signature==null) throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED,"invalid_signature","Missing webhook signature");
        String[] parts=signature.split(","); String timestamp=null,provided=null;
        for(String part:parts){String[] pair=part.trim().split("=",2);if(pair.length==2){if(pair[0].equals("t"))timestamp=pair[1];if(pair[0].equals("v1"))provided=pair[1];}}
        try {
            long t=Long.parseLong(timestamp); if(Math.abs(Instant.now().getEpochSecond()-t)>300) throw new Exception("stale");
            Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(secret,"HmacSHA256"));byte[] expected=mac.doFinal((timestamp+"."+new String(raw,StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8));
            if(provided==null||!MessageDigest.isEqual(HexFormat.of().parseHex(provided),expected)) throw new Exception("mismatch");
        } catch(Exception e){throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED,"invalid_signature","Invalid or expired webhook signature");}
        Requests.PaymentEvent event;
        try{event=mapper.readValue(raw,Requests.PaymentEvent.class);}catch(Exception e){throw ApiException.bad("Invalid payment event body");}
        if(event.id()==null||event.data()==null||event.data().order_id()==null||event.data().amount()==null||!"payment.succeeded".equals(event.type())) throw ApiException.bad("Unsupported payment event");
        String order=event.data().order_id().toString();
        List<Map<String,Object>> rows=db.queryForList("SELECT status,total FROM orders WHERE id=? FOR UPDATE",order);
        if(rows.isEmpty()) throw ApiException.missing("Order");
        if(((BigDecimal)rows.get(0).get("total")).compareTo(event.data().amount())!=0) throw ApiException.conflict("Payment amount does not match order total");
        int inserted=db.update("INSERT IGNORE INTO payment_events(event_id,order_id) VALUES(?,?)",event.id(),order);
        if(inserted==0) throw ApiException.conflict("Payment event already processed");
        if(!"PAYMENT_PENDING".equals(rows.get(0).get("status"))) throw ApiException.conflict("Order is not awaiting payment");
        db.update("UPDATE orders SET status='PLACED',updated_at=UTC_TIMESTAMP(3) WHERE id=?",order);
        db.update("INSERT INTO order_events(order_id,type,data) VALUES(?, 'payment_succeeded', JSON_OBJECT('event_id',?))",order,event.id());
        hub.publish(order,"status",Map.of("order_id",order,"status","PLACED"));
        return Map.of("received",true,"order_id",order,"status","PLACED");
    }
}
