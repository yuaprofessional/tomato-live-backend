package com.tomato.live.payments;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.api.ApiException;
import com.tomato.live.tracking.TrackingHub;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PaymentServiceTest {
    private static final String SECRET="whsec_aiopen_r2_test";
    @Test void forgedWebhookSignatureIsRejectedBeforeDatabaseAccess() {
        JdbcTemplate db=mock(JdbcTemplate.class); PaymentService service=new PaymentService(db,new ObjectMapper(),mock(TrackingHub.class),SECRET);
        ApiException error=assertThrows(ApiException.class,()->service.receive("t="+Instant.now().getEpochSecond()+",v1="+"00".repeat(32),"{}".getBytes(StandardCharsets.UTF_8)));
        assertEquals(HttpStatus.UNAUTHORIZED,error.status()); verifyNoInteractions(db);
    }
    @Test void validSignedEventMovesPaidOrderToPlaced() throws Exception {
        JdbcTemplate db=mock(JdbcTemplate.class); String order="a2ed65de-7ed1-49a1-a2a1-aae88ce6d836";
        when(db.queryForList(anyString(),any(Object[].class))).thenReturn(java.util.List.of(java.util.Map.of("status","PAYMENT_PENDING","total",new java.math.BigDecimal("12.50"))));
        when(db.update(anyString(),any(Object[].class))).thenReturn(1);
        PaymentService service=new PaymentService(db,new ObjectMapper(),mock(TrackingHub.class),SECRET);
        String body="{\"id\":\"evt-1\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\""+order+"\",\"amount\":12.50}}";
        String timestamp=String.valueOf(Instant.now().getEpochSecond());
        Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
        String signature="t="+timestamp+",v1="+HexFormat.of().formatHex(mac.doFinal((timestamp+"."+body).getBytes(StandardCharsets.UTF_8)));
        var result=service.receive(signature,body.getBytes(StandardCharsets.UTF_8));
        assertEquals("PLACED",result.get("status"));
        verify(db).update(contains("INSERT IGNORE INTO payment_events"),any(Object[].class));
        verify(db).update(contains("UPDATE orders SET status='PLACED'"),any(Object[].class));
    }
}
