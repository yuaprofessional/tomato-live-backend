package com.tomato.live.orders;

import com.tomato.live.api.ApiException;
import com.tomato.live.auth.ActorPrincipal;
import com.tomato.live.tracking.TrackingHub;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OrderServiceTest {
    @Test void illegalTransitionIsRejectedBeforeAnyWrite() {
        JdbcTemplate db=mock(JdbcTemplate.class); TrackingHub hub=mock(TrackingHub.class);
        UUID restaurant=UUID.randomUUID(), actorId=UUID.randomUUID(); String orderId=UUID.randomUUID().toString();
        when(db.queryForMap(contains("FOR UPDATE"),eq(orderId))).thenReturn(Map.of("id",orderId,"status","READY","restaurant_id",restaurant.toString(),"customer_id",UUID.randomUUID().toString()));
        OrderService service=new OrderService(db,hub);
        ApiException error=assertThrows(ApiException.class,()->service.changeStatus(new ActorPrincipal(restaurant,"restaurant"),orderId,"ACCEPTED"));
        assertEquals(HttpStatus.CONFLICT,error.status());
        verify(db,never()).update(anyString(),any(Object[].class));
    }
    @Test void idempotencyHeaderIsRequired() {
        JdbcTemplate db=mock(JdbcTemplate.class); OrderService service=new OrderService(db,mock(TrackingHub.class));
        ApiException error=assertThrows(ApiException.class,()->service.create(new ActorPrincipal(UUID.randomUUID(),"customer")," ",null));
        assertEquals("invalid_request",error.code());
        verifyNoInteractions(db);
    }
}
