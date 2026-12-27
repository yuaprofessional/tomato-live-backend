package com.tomato.live.orders;

import com.tomato.live.api.ApiException;
import com.tomato.live.api.Requests;
import com.tomato.live.auth.ActorPrincipal;
import com.tomato.live.tracking.TrackingHub;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
public class OrderService {
    private final JdbcTemplate db; private final TrackingHub hub;
    public OrderService(JdbcTemplate db, TrackingHub hub){this.db=db;this.hub=hub;}
    @Transactional public Map<String,Object> create(ActorPrincipal actor, String key, Requests.CreateOrder req) {
        if(key==null || key.isBlank() || key.length()>160) throw ApiException.bad("A valid Idempotency-Key header is required");
        if(!"customer".equals(actor.role())) throw ApiException.forbidden();
        Integer restaurant = db.query("SELECT 1 FROM actors WHERE id=? AND role='restaurant'", rs->rs.next()?1:null,req.restaurant_id().toString());
        if(restaurant==null) throw ApiException.bad("restaurant_id must identify a restaurant");
        String id=UUID.randomUUID().toString();
        db.update("INSERT IGNORE INTO orders(id,customer_id,restaurant_id,status,total,delivery_lat,delivery_lng,idempotency_key) VALUES(?,?,?,'PAYMENT_PENDING',?,?,?,?)",id,actor.id().toString(),req.restaurant_id().toString(),req.total(),req.lat(),req.lng(),key);
        return db.queryForMap("SELECT id,status,total,customer_id,restaurant_id,delivery_lat AS lat,delivery_lng AS lng,created_at FROM orders WHERE customer_id=? AND idempotency_key=?",actor.id().toString(),key);
    }
    public Map<String,Object> get(ActorPrincipal actor,String id) {
        Map<String,Object> o=order(id);
        boolean allowed="admin".equals(actor.role()) || actor.id().toString().equals(o.get("customer_id")) || actor.id().toString().equals(o.get("restaurant_id"));
        if(!allowed && "rider".equals(actor.role())) allowed=db.queryForObject("SELECT COUNT(*) FROM assignments WHERE order_id=? AND rider_id=?",Integer.class,id,actor.id().toString())>0;
        if(!allowed) throw ApiException.forbidden();
        o.remove("customer_id"); o.remove("restaurant_id"); return o;
    }
    @Transactional public Map<String,Object> changeStatus(ActorPrincipal actor,String id,String next) {
        Map<String,Object> current=lockOrder(id); String from=(String)current.get("status");
        boolean legal=switch(from){case "PAYMENT_PENDING" -> "CANCELLED".equals(next);case "PLACED" -> "ACCEPTED".equals(next)||"CANCELLED".equals(next);case "ACCEPTED" -> "READY".equals(next)||"CANCELLED".equals(next);case "READY" -> "PICKED_UP".equals(next)||"CANCELLED".equals(next);case "PICKED_UP" -> "DELIVERED".equals(next);default -> false;};
        if(!legal) throw ApiException.conflict("Illegal order status transition: "+from+" to "+next);
        String restaurant=(String)current.get("restaurant_id");
        if(("ACCEPTED".equals(next)||"READY".equals(next)) && !"admin".equals(actor.role()) && (!"restaurant".equals(actor.role())||!actor.id().toString().equals(restaurant))) throw ApiException.forbidden();
        if(("PICKED_UP".equals(next)||"DELIVERED".equals(next)) && !"admin".equals(actor.role())) {
            if(!"rider".equals(actor.role()) || db.queryForObject("SELECT COUNT(*) FROM assignments WHERE order_id=? AND rider_id=? AND finished_at IS NULL",Integer.class,id,actor.id().toString())==0) throw ApiException.forbidden();
        }
        if("CANCELLED".equals(next) && !"admin".equals(actor.role()) && !("customer".equals(actor.role())&&actor.id().toString().equals(current.get("customer_id"))) && !("restaurant".equals(actor.role())&&actor.id().toString().equals(restaurant))) throw ApiException.forbidden();
        db.update("UPDATE orders SET status=?,updated_at=UTC_TIMESTAMP(3) WHERE id=?",next,id);
        db.update("INSERT INTO order_events(order_id,type,data) VALUES(?,?,JSON_OBJECT('from',?,'to',?))",id,"status",from,next);
        if("READY".equals(next)) db.update("INSERT IGNORE INTO dispatch_jobs(order_id) VALUES(?)",id);
        if("DELIVERED".equals(next)||"CANCELLED".equals(next)) db.update("UPDATE assignments SET finished_at=UTC_TIMESTAMP(3) WHERE order_id=? AND finished_at IS NULL",id);
        if("CANCELLED".equals(next)) { db.update("UPDATE offers SET state='DECLINED' WHERE order_id=? AND state='PENDING'",id); db.update("DELETE FROM dispatch_jobs WHERE order_id=?",id); }
        hub.publish(id,"status",Map.of("order_id",id,"status",next));
        return get(actor,id);
    }
    public Map<String,Object> order(String id) {
        try { return db.queryForMap("SELECT id,status,total,customer_id,restaurant_id,delivery_lat AS lat,delivery_lng AS lng,created_at,updated_at FROM orders WHERE id=?",id); }
        catch(org.springframework.dao.EmptyResultDataAccessException e){throw ApiException.missing("Order");}
    }
    public List<Map<String,Object>> assignments(String id) { return db.queryForList("SELECT rider_id FROM assignments WHERE order_id=? AND finished_at IS NULL",id); }
    public Map<String,Object> lockOrder(String id) {
        try { return db.queryForMap("SELECT id,status,total,customer_id,restaurant_id,delivery_lat AS lat,delivery_lng AS lng FROM orders WHERE id=? FOR UPDATE",id); }
        catch(org.springframework.dao.EmptyResultDataAccessException e){throw ApiException.missing("Order");}
    }
}
