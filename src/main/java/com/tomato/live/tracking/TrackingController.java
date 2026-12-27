package com.tomato.live.tracking;

import com.tomato.live.auth.CurrentActor;
import com.tomato.live.locations.LocationService;
import com.tomato.live.orders.OrderService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.util.*;

@RestController
@RequestMapping("/api/orders")
public class TrackingController {
    private final TrackingHub hub; private final OrderService orders; private final LocationService locations;
    public TrackingController(TrackingHub hub,OrderService orders,LocationService locations){this.hub=hub;this.orders=orders;this.locations=locations;}
    @GetMapping(value="/{id}/track",produces="text/event-stream") public SseEmitter track(@PathVariable String id){
        var actor=CurrentActor.get(); Map<String,Object> order=orders.get(actor,id); SseEmitter emitter=hub.subscribe(id);
        hub.publish(id,"status",Map.of("order_id",id,"status",order.get("status")));
        List<Map<String,Object>> assigned=orders.assignments(id);
        if(!assigned.isEmpty()) {
            String rider=(String)assigned.get(0).get("rider_id"); Map<String,Object> point=locations.current(rider);
            if(Boolean.TRUE.equals(point.get("online"))) {
                double km=LocationService.haversine(((Number)point.get("lat")).doubleValue(),((Number)point.get("lng")).doubleValue(),((Number)order.get("lat")).doubleValue(),((Number)order.get("lng")).doubleValue());
                hub.publish(id,"location",Map.of("order_id",id,"rider_id",rider,"lat",point.get("lat"),"lng",point.get("lng"),"eta_minutes",Math.max(1,Math.round(km/20.0*60))));
            }
        }
        return emitter;
    }
}
