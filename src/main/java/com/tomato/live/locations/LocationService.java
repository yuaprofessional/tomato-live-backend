package com.tomato.live.locations;

import com.tomato.live.api.ApiException;
import com.tomato.live.tracking.TrackingHub;
import org.springframework.data.geo.*;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.*;

@Service
public class LocationService {
    private static final String GEO_KEY="tomato:riders:geo", PING_KEY="tomato:riders:last_ping";
    private final StringRedisTemplate redis; private final JdbcTemplate db; private final TrackingHub hub;
    public LocationService(StringRedisTemplate redis,JdbcTemplate db,TrackingHub hub){this.redis=redis;this.db=db;this.hub=hub;}
    @Transactional public void update(String rider,double lat,double lng) {
        Integer exists=db.query("SELECT 1 FROM riders WHERE actor_id=?",rs->rs.next()?1:null,rider);
        if(exists==null) throw ApiException.missing("Rider");
        db.update("UPDATE riders SET lat=?,lng=?,location_at=UTC_TIMESTAMP(3) WHERE actor_id=?",lat,lng,rider);
        redis.opsForGeo().add(GEO_KEY,new Point(lng,lat),rider);
        redis.opsForZSet().add(PING_KEY,rider,(double)Instant.now().toEpochMilli());
        var orders=db.queryForList("SELECT order_id FROM assignments WHERE rider_id=? AND finished_at IS NULL",rider);
        for(var row:orders){String order=(String)row.get("order_id"); double km=distanceKm(lat,lng,order); long eta=Math.max(1,Math.round(km/20.0*60)); hub.publish(order,"location",Map.of("order_id",order,"rider_id",rider,"lat",lat,"lng",lng,"eta_minutes",eta));}
    }
    public List<String> nearby(double lat,double lng,double radiusKm) {
        var results=redis.opsForGeo().radius(GEO_KEY,new Circle(new Point(lng,lat),new Distance(radiusKm,Metrics.KILOMETERS)),RedisGeoCommands.GeoRadiusCommandArgs.newGeoRadiusArgs().sortAscending().limit(100));
        if(results==null) return List.of();
        return results.getContent().stream().map(r->r.getContent().getName()).filter(this::online).toList();
    }
    public boolean online(String rider){Double last=redis.opsForZSet().score(PING_KEY,rider);return last!=null && Instant.now().toEpochMilli()-last<60_000;}
    public Map<String,Object> current(String rider){
        List<Map<String,Object>> rows=db.queryForList("SELECT lat,lng,location_at FROM riders WHERE actor_id=?",rider);
        if(rows.isEmpty()||rows.get(0).get("lat")==null||!online(rider)) return Map.of("online",false);
        return Map.of("online",true,"lat",rows.get(0).get("lat"),"lng",rows.get(0).get("lng"),"location_at",rows.get(0).get("location_at"));
    }
    public Double locationLat(String rider){return db.query("SELECT lat FROM riders WHERE actor_id=?",rs->rs.next()?((Number)rs.getObject(1)).doubleValue():null,rider);}
    public double distanceKm(double lat,double lng,String order){var row=db.queryForMap("SELECT delivery_lat,delivery_lng FROM orders WHERE id=?",order);return haversine(lat,lng,((Number)row.get("delivery_lat")).doubleValue(),((Number)row.get("delivery_lng")).doubleValue());}
    public static double haversine(double lat1,double lon1,double lat2,double lon2){double r=6371, dLat=Math.toRadians(lat2-lat1),dLon=Math.toRadians(lon2-lon1);double a=Math.sin(dLat/2)*Math.sin(dLat/2)+Math.cos(Math.toRadians(lat1))*Math.cos(Math.toRadians(lat2))*Math.sin(dLon/2)*Math.sin(dLon/2);return r*2*Math.atan2(Math.sqrt(a),Math.sqrt(1-a));}
}
