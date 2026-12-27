package com.tomato.live.payments;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {
    private final PaymentService payments;
    public PaymentController(PaymentService payments){this.payments=payments;}
    @PostMapping(value="/webhook",consumes=MediaType.APPLICATION_JSON_VALUE) public Map<String,Object> webhook(@RequestHeader(value="X-Signature",required=false) String signature,@RequestBody byte[] raw){return payments.receive(signature,raw);}
}
