package com.tomato.live.locations;

import com.tomato.live.api.Requests;
import com.tomato.live.auth.CurrentActor;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/riders")
public class LocationController {
    private final LocationService locations;
    public LocationController(LocationService locations){this.locations=locations;}
    @PostMapping("/{id}/location") public Map<String,Object> ping(@PathVariable UUID id,@Valid @RequestBody Requests.Location body){
        CurrentActor.requireRole("rider","admin"); CurrentActor.requireActor(id); locations.update(id.toString(),body.lat(),body.lng());
        return Map.of("ok",true,"received_at",java.time.Instant.now().toString());
    }
}
