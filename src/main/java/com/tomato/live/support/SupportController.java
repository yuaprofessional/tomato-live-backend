package com.tomato.live.support;

import com.tomato.live.api.Requests;
import com.tomato.live.auth.CurrentActor;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/support")
public class SupportController {
    private final SupportService support;
    public SupportController(SupportService support){this.support=support;}
    @PostMapping("/ask") public Map<String,Object> ask(@Valid @RequestBody Requests.SupportQuestion req){CurrentActor.requireRole("customer","admin");return support.ask(CurrentActor.get(),req.order_id(),req.question());}
}
