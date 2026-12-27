package com.tomato.live.api;

import jakarta.validation.constraints.*;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.UUID;

public final class Requests {
    private Requests() {}
    public record CreateOrder(@NotNull UUID restaurant_id, @NotNull @DecimalMin("0.01") BigDecimal total,
                              @DecimalMin("-90.0") @DecimalMax("90.0") double lat,
                              @DecimalMin("-180.0") @DecimalMax("180.0") double lng) {}
    public record ChangeStatus(@NotBlank String status) {}
    public record Location(@DecimalMin("-90.0") @DecimalMax("90.0") double lat,
                           @DecimalMin("-180.0") @DecimalMax("180.0") double lng) {}
    public record EvalActors(@Min(0) @Max(500) int riders, @Min(0) @Max(100) int restaurants,
                             @Min(0) @Max(500) int customers, @NotNull @Valid Near near, @Min(1) @Max(10) int rider_capacity) {}
    public record Near(@DecimalMin("-90.0") @DecimalMax("90.0") double lat,
                       @DecimalMin("-180.0") @DecimalMax("180.0") double lng) {}
    public record SupportQuestion(@NotBlank String question, UUID order_id) {}
    public record PaymentEvent(String id, String type, PaymentData data) {}
    public record PaymentData(UUID order_id, BigDecimal amount) {}
}
