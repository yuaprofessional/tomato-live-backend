package com.tomato.live.eval;

import com.tomato.live.api.ApiException;
import com.tomato.live.api.Requests;
import com.tomato.live.auth.JwtService;
import com.tomato.live.locations.LocationService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/eval")
public class EvalController {
    private final JdbcTemplate db; private final JwtService jwt; private final LocationService locations; private final boolean enabled;
    public EvalController(JdbcTemplate db, JwtService jwt, LocationService locations, @Value("${app.eval-hooks-enabled}") boolean enabled) { this.db=db; this.jwt=jwt; this.locations=locations; this.enabled=enabled; }
    @PostMapping("/actors") public Map<String,Object> create(@Valid @RequestBody Requests.EvalActors req) {
        if (!enabled) throw new ApiException(org.springframework.http.HttpStatus.NOT_FOUND,"not_found","Not found");
        var riders = new ArrayList<Map<String,Object>>(); var restaurants = new ArrayList<Map<String,Object>>(); var customers = new ArrayList<Map<String,Object>>();
        for (int i=0;i<req.riders();i++) { UUID id=actor("rider", "Test Rider " +(i+1)); db.update("INSERT INTO riders(actor_id,capacity) VALUES(?,?)",id.toString(),req.rider_capacity()); seedLocation(id,req.near(),i); riders.add(Map.of("id",id,"token",jwt.issue(id,"rider"),"capacity",req.rider_capacity())); }
        for (int i=0;i<req.restaurants();i++) { UUID id=actor("restaurant","Test Restaurant "+(i+1)); restaurants.add(Map.of("id",id,"token",jwt.issue(id,"restaurant"))); }
        for (int i=0;i<req.customers();i++) { UUID id=actor("customer","Test Customer "+(i+1)); customers.add(Map.of("id",id,"token",jwt.issue(id,"customer"))); }
        return Map.of("riders",riders,"restaurants",restaurants,"customers",customers);
    }
    private UUID actor(String role,String name) { UUID id=UUID.randomUUID(); db.update("INSERT INTO actors(id,role,name) VALUES(?,?,?)",id.toString(),role,name); return id; }
    private void seedLocation(UUID id, Requests.Near near, int i) { if (near != null) locations.update(id.toString(),near.lat()+i*0.0003,near.lng()+i*0.0003); }
}
