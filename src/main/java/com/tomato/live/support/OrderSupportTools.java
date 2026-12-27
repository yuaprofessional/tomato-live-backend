package com.tomato.live.support;

import com.tomato.live.auth.ActorPrincipal;
import com.tomato.live.locations.LocationService;
import com.tomato.live.orders.OrderService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.*;

/** Read-only tools: every fact returned to the assistant comes from the order system. */
@Service
public class OrderSupportTools {
    private final JdbcTemplate db; private final OrderService orders; private final LocationService locations;
    public OrderSupportTools(JdbcTemplate db,OrderService orders,LocationService locations){this.db=db;this.orders=orders;this.locations=locations;}
    public Map<String,Object> lookupOrder(ActorPrincipal actor,UUID orderId) {
        Map<String,Object> order=orders.get(actor,orderId.toString());
        List<Map<String,Object>> assigned=db.queryForList("SELECT rider_id FROM assignments WHERE order_id=? AND finished_at IS NULL",orderId.toString());
        String rider=assigned.isEmpty()?null:(String)assigned.get(0).get("rider_id");
        Map<String,Object> location=rider==null?Map.of("online",false):locations.current(rider);
        String status=String.valueOf(order.get("status"));
        String reason=delayReason(status,rider,location);
        var facts=new LinkedHashMap<String,Object>(); facts.put("order_id",orderId.toString());facts.put("status",status);facts.put("rider_assigned",rider!=null);facts.put("delay_reason",reason);
        if(rider!=null){facts.put("rider_id",rider);facts.put("rider_online",location.get("online"));if(Boolean.TRUE.equals(location.get("online"))){facts.put("rider_lat",location.get("lat"));facts.put("rider_lng",location.get("lng"));}}
        return facts;
    }
    private String delayReason(String status,String rider,Map<String,Object> location){
        if("DELIVERED".equals(status))return "none_delivered";
        if("PAYMENT_PENDING".equals(status))return "payment_pending";
        if("PLACED".equals(status))return "restaurant_not_yet_accepted";
        if("ACCEPTED".equals(status))return "restaurant_preparing_order";
        if("READY".equals(status)&&rider==null)return "waiting_for_rider";
        if(rider!=null&&!Boolean.TRUE.equals(location.get("online")))return "rider_location_stale";
        if("PICKED_UP".equals(status))return "delivery_in_progress";
        return "no_delay_data";
    }
}
