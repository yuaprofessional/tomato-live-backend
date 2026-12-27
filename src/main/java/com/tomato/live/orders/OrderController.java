package com.tomato.live.orders;

import com.tomato.live.api.Requests;
import com.tomato.live.auth.CurrentActor;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderService orders;
    public OrderController(OrderService orders){this.orders=orders;}
    @PostMapping public Map<String,Object> create(@RequestHeader(value="Idempotency-Key",required=false) String key,@Valid @RequestBody Requests.CreateOrder body){return orders.create(CurrentActor.get(),key,body);}
    @PostMapping("/{id}/status") public Map<String,Object> status(@PathVariable String id,@Valid @RequestBody Requests.ChangeStatus body){return orders.changeStatus(CurrentActor.get(),id,body.status().toUpperCase());}
    @GetMapping("/{id}") public Map<String,Object> get(@PathVariable String id){return orders.get(CurrentActor.get(),id);}
}
