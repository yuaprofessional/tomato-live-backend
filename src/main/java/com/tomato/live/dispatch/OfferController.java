package com.tomato.live.dispatch;

import com.tomato.live.auth.CurrentActor;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/riders/{id}/offers")
public class OfferController {
    private final DispatchService dispatch;
    public OfferController(DispatchService dispatch){this.dispatch=dispatch;}
    @GetMapping public Map<String,Object> list(@PathVariable UUID id){CurrentActor.requireRole("rider","admin");CurrentActor.requireActor(id);return Map.of("offers",dispatch.offers(id.toString()));}
    @PostMapping("/{offerId}/accept") public Map<String,Object> accept(@PathVariable UUID id,@PathVariable UUID offerId){CurrentActor.requireRole("rider","admin");CurrentActor.requireActor(id);return dispatch.accept(id.toString(),offerId.toString());}
}
