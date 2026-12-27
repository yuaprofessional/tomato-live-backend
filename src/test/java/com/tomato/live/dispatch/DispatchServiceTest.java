package com.tomato.live.dispatch;

import com.tomato.live.api.ApiException;
import com.tomato.live.locations.LocationService;
import com.tomato.live.tracking.TrackingHub;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DispatchServiceTest {
    @Test void noNearbyRiderLeavesReadyOrderQueuedForRetry() {
        JdbcTemplate db=mock(JdbcTemplate.class); LocationService locations=mock(LocationService.class);
        long jobId=7; String orderId=UUID.randomUUID().toString();
        when(db.queryForList(contains("FROM dispatch_jobs WHERE"))).thenReturn(List.of(Map.of("id",jobId,"order_id",orderId)));
        when(db.queryForMap(contains("FROM orders WHERE"),eq(orderId))).thenReturn(Map.of("status","READY","delivery_lat",12.0,"delivery_lng",77.0));
        when(locations.nearby(12.0,77.0,8)).thenReturn(List.of());
        DispatchService service=new DispatchService(db,locations,mock(TrackingHub.class));
        assertTrue(service.processOne());
        verify(db).update(contains("SET available_at=DATE_ADD"),eq(jobId));
    }
    @Test void expiredOfferCannotBeAccepted() {
        JdbcTemplate db=mock(JdbcTemplate.class); String offerId=UUID.randomUUID().toString(),orderId=UUID.randomUUID().toString(),riderId=UUID.randomUUID().toString();
        when(db.queryForList(contains("FROM offers WHERE id=?"),eq(offerId),eq(riderId))).thenReturn(List.of(Map.of("id",offerId,"order_id",orderId,"state","PENDING","expires_at",Timestamp.from(Instant.now().minusSeconds(2)))));
        DispatchService service=new DispatchService(db,mock(LocationService.class),mock(TrackingHub.class));
        ApiException error=assertThrows(ApiException.class,()->service.accept(riderId,offerId));
        assertEquals(HttpStatus.CONFLICT,error.status());
        verify(db,never()).update(anyString(),any(Object[].class));
    }
}
