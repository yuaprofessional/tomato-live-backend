package com.tomato.live.dispatch;

import com.tomato.live.api.ApiException;
import com.tomato.live.locations.LocationService;
import com.tomato.live.tracking.TrackingHub;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
public class DispatchService {
    private final JdbcTemplate db; private final LocationService locations; private final TrackingHub hub;
    public DispatchService(JdbcTemplate db,LocationService locations,TrackingHub hub){this.db=db;this.locations=locations;this.hub=hub;}
    @Transactional public boolean processOne() {
        List<Map<String,Object>> jobs=db.queryForList("SELECT id,order_id FROM dispatch_jobs WHERE available_at<=UTC_TIMESTAMP(3) ORDER BY id LIMIT 1 FOR UPDATE SKIP LOCKED");
        if(jobs.isEmpty()) return false;
        long job=((Number)jobs.get(0).get("id")).longValue(); String order=(String)jobs.get(0).get("order_id");
        Map<String,Object> row;
        try{row=db.queryForMap("SELECT status,delivery_lat,delivery_lng FROM orders WHERE id=? FOR UPDATE",order);}catch(Exception e){db.update("DELETE FROM dispatch_jobs WHERE id=?",job);return true;}
        if(!"READY".equals(row.get("status"))){db.update("DELETE FROM dispatch_jobs WHERE id=?",job);return true;}
        double lat=((Number)row.get("delivery_lat")).doubleValue(),lng=((Number)row.get("delivery_lng")).doubleValue();
        for(String rider:locations.nearby(lat,lng,8)) {
            List<Map<String,Object>> r=db.queryForList("SELECT capacity FROM riders WHERE actor_id=? FOR UPDATE",rider);
            if(r.isEmpty()) continue;
            int cap=((Number)r.get(0).get("capacity")).intValue();
            Integer reserved=db.queryForObject("SELECT (SELECT COUNT(*) FROM assignments WHERE rider_id=? AND finished_at IS NULL)+(SELECT COUNT(*) FROM offers WHERE rider_id=? AND state='PENDING' AND expires_at>UTC_TIMESTAMP(3))",Integer.class,rider,rider);
            if(reserved>=cap) continue;
            String offer=UUID.randomUUID().toString();
            db.update("INSERT INTO offers(id,order_id,rider_id,state,expires_at) VALUES(?,?,?,'PENDING',DATE_ADD(UTC_TIMESTAMP(3),INTERVAL 30 SECOND))",offer,order,rider);
            db.update("DELETE FROM dispatch_jobs WHERE id=?",job);
            hub.publish(order,"offer_created",Map.of("order_id",order,"offer_id",offer,"rider_id",rider,"expires_in_seconds",30));
            return true;
        }
        db.update("UPDATE dispatch_jobs SET available_at=DATE_ADD(UTC_TIMESTAMP(3),INTERVAL 5 SECOND),attempts=attempts+1 WHERE id=?",job);
        return true;
    }
    @Transactional public void expireOffers() {
        List<Map<String,Object>> expired=db.queryForList("SELECT id,order_id FROM offers WHERE state='PENDING' AND expires_at<=UTC_TIMESTAMP(3) ORDER BY expires_at LIMIT 100 FOR UPDATE SKIP LOCKED");
        for(var offer:expired) {
            String id=(String)offer.get("id"), order=(String)offer.get("order_id");
            db.update("UPDATE offers SET state='EXPIRED' WHERE id=? AND state='PENDING'",id);
            db.update("INSERT INTO dispatch_jobs(order_id) SELECT ? FROM orders WHERE id=? AND status='READY' ON DUPLICATE KEY UPDATE available_at=UTC_TIMESTAMP(3),attempts=attempts+1",order,order);
        }
    }
    public List<Map<String,Object>> offers(String rider) {
        return db.queryForList("SELECT id AS offer_id,order_id FROM offers WHERE rider_id=? AND state='PENDING' AND expires_at>UTC_TIMESTAMP(3) ORDER BY created_at",rider);
    }
    @Transactional public Map<String,Object> accept(String rider,String offerId) {
        List<Map<String,Object>> rows=db.queryForList("SELECT id,order_id,state,expires_at FROM offers WHERE id=? AND rider_id=? FOR UPDATE",offerId,rider);
        if(rows.isEmpty()) throw ApiException.missing("Offer");
        Map<String,Object> offer=rows.get(0); String order=(String)offer.get("order_id");
        if(!"PENDING".equals(offer.get("state")) || !((java.sql.Timestamp)offer.get("expires_at")).toInstant().isAfter(java.time.Instant.now())) throw ApiException.conflict("Offer expired or already handled");
        List<Map<String,Object>> orders=db.queryForList("SELECT status FROM orders WHERE id=? FOR UPDATE",order);
        if(orders.isEmpty()||!"READY".equals(orders.get(0).get("status"))) throw ApiException.conflict("Order is no longer ready for dispatch");
        List<Map<String,Object>> riders=db.queryForList("SELECT capacity FROM riders WHERE actor_id=? FOR UPDATE",rider);
        if(riders.isEmpty()) throw ApiException.missing("Rider");
        int capacity=((Number)riders.get(0).get("capacity")).intValue();
        Integer used=db.queryForObject("SELECT (SELECT COUNT(*) FROM assignments WHERE rider_id=? AND finished_at IS NULL)+(SELECT COUNT(*) FROM offers WHERE rider_id=? AND state='PENDING' AND expires_at>UTC_TIMESTAMP(3))",Integer.class,rider,rider);
        if(used>capacity) throw ApiException.conflict("Rider capacity is full");
        db.update("INSERT INTO assignments(order_id,rider_id) VALUES(?,?)",order,rider);
        db.update("UPDATE offers SET state='ACCEPTED' WHERE id=?",offerId);
        db.update("DELETE FROM dispatch_jobs WHERE order_id=?",order);
        db.update("INSERT INTO order_events(order_id,type,data) VALUES(?, 'rider_assigned', JSON_OBJECT('rider_id',?))",order,rider);
        hub.publish(order,"rider_assigned",Map.of("order_id",order,"rider_id",rider));
        return Map.of("accepted",true,"order_id",order,"offer_id",offerId);
    }
}
