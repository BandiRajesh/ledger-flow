package io.github.bandirajesh.ledgerflow;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record JournalRequest(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,80}") String idempotencyKey,
        @NotBlank @Pattern(regexp = "[A-Z0-9_-]{1,40}") String debitAccount,
        @NotBlank @Pattern(regexp = "[A-Z0-9_-]{1,40}") String creditAccount,
        @NotNull @DecimalMin("0.01") @Digits(integer = 16, fraction = 2) BigDecimal amount,
        @NotBlank @Size(max = 200) String reference) {}
