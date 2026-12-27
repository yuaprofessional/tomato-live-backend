package com.tomato.live.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.api.ApiException;
import com.tomato.live.auth.ActorPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import java.util.*;

@Service
public class SupportService {
    private final OrderSupportTools tools; private final ObjectMapper mapper; private final String apiKey,model; private final RestClient client;
    public SupportService(OrderSupportTools tools,ObjectMapper mapper,@Value("${app.openai-api-key}") String apiKey,@Value("${app.openai-model}") String model){this.tools=tools;this.mapper=mapper;this.apiKey=apiKey;this.model=model;this.client=RestClient.builder().baseUrl("https://api.openai.com/v1").build();}
    public Map<String,Object> ask(ActorPrincipal actor,UUID orderId,String question){
        if(orderId==null) throw ApiException.bad("order_id is required so support can look up the correct order");
        Map<String,Object> facts=tools.lookupOrder(actor,orderId); // Application tool call is the source of truth.
        String answer=apiKey.isBlank()?groundedFallback(question,facts):askModel(question,orderId,facts);
        return Map.of("answer",answer,"order_id",orderId,"status",facts.get("status"),"delay_reason",facts.get("delay_reason"));
    }
    private String askModel(String question,UUID orderId,Map<String,Object> facts){
        try {
            Map<String,Object> tool=Map.of("type","function","name","get_order_facts","description","Fetch the authenticated customer's order status and current rider facts. Use this before answering.","parameters",Map.of("type","object","properties",Map.of("order_id",Map.of("type","string")),"required",List.of("order_id"),"additionalProperties",false),"strict",true);
            Map<String,Object> first=client.post().uri("/responses").header("Authorization","Bearer "+apiKey).body(Map.of("model",model,"instructions","Answer delivery support questions only using get_order_facts. Never infer or invent order status, rider location, or delay details. If facts are missing, say so. Keep the answer concise.","input",question+" Order ID: "+orderId,"tools",List.of(tool),"tool_choice",Map.of("type","function","name","get_order_facts"))).retrieve().body(Map.class);
            JsonNode functionCall=null; for(JsonNode item:mapper.valueToTree(first).path("output")) if("function_call".equals(item.path("type").asText())&&"get_order_facts".equals(item.path("name").asText())){functionCall=item;break;}
            if(functionCall==null) return groundedFallback(question,facts);
            String callId=functionCall.path("call_id").asText();
            Map<String,Object> toolOutput=Map.of("type","function_call_output","call_id",callId,"output",mapper.writeValueAsString(facts));
            Map<String,Object> second=client.post().uri("/responses").header("Authorization","Bearer "+apiKey).body(Map.of("model",model,"instructions","Use only the supplied tool output. Do not add facts. If asked for an ETA, say it is unavailable unless provided. Return one short customer-facing answer.","input",List.of(functionCall,toolOutput))).retrieve().body(Map.class);
            JsonNode root=mapper.valueToTree(second);String text=root.path("output_text").asText("").trim();
            if(text.isBlank() || mentionsWrongStatus(text,String.valueOf(facts.get("status")))) return groundedFallback(question,facts);
            return text;
        } catch(Exception e){return groundedFallback(question,facts);}
    }
    private boolean mentionsWrongStatus(String answer,String actual){
        var matcher=java.util.regex.Pattern.compile("(?i)\\b(PAYMENT_PENDING|PLACED|ACCEPTED|READY|PICKED_UP|DELIVERED|CANCELLED)\\b").matcher(answer);
        while(matcher.find()) if(!matcher.group().equalsIgnoreCase(actual)) return true;
        return false;
    }
    private String groundedFallback(String question,Map<String,Object> facts){
        String status=String.valueOf(facts.get("status")),reason=String.valueOf(facts.get("delay_reason"));String q=question.toLowerCase(Locale.ROOT);
        if(q.contains("where")||q.contains("track")||q.contains("location")){
            if("DELIVERED".equals(status)) return "Your order is marked delivered.";
            if(!Boolean.TRUE.equals(facts.get("rider_assigned"))) return "Your order is "+status.toLowerCase(Locale.ROOT)+". No rider has been assigned yet.";
            if(Boolean.TRUE.equals(facts.get("rider_online"))) return "Your order is "+status.toLowerCase(Locale.ROOT)+". Your rider's latest location is latitude "+facts.get("rider_lat")+", longitude "+facts.get("rider_lng")+".";
            return "Your order is "+status.toLowerCase(Locale.ROOT)+". A rider is assigned, but their location is not recent.";
        }
        if(q.contains("late")||q.contains("delay")||q.contains("why")) return "Your order is "+status.toLowerCase(Locale.ROOT)+". Current delay reason: "+reason.replace('_',' ')+".";
        return "I looked up your order. Its current status is "+status.toLowerCase(Locale.ROOT)+".";
    }
}
