package app.hopps.bankimport.api.dto;

import app.hopps.bankimport.domain.BankAccountType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Request payload for creating a new bank account. Only {@code name} is required. {@code accountType} null means BANK.
 * A bank account's {@code iban} is optional, but checked when given; a PayPal account needs its {@code paypalEmail}
 * instead and has no IBAN, and a Pleo account has neither. {@code bommelId}, when null, defaults to the organization's
 * root bommel server-side.
 */
public record BankAccountCreateRequest(
        @NotBlank String name,
        BankAccountType accountType,
        @Size(max = 42) String iban,
        @Email @Size(max = 254) String paypalEmail,
        @Size(max = 11) String bic,
        String bankName,
        String accountHolder,
        @Pattern(regexp = "^[A-Z]{3}$", message = "Currency must be a 3-letter ISO 4217 code") String currency,
        BigDecimal openingBalance,
        LocalDate openingBalanceDate,
        String description,
        String color,
        Long defaultSchemaId,
        Long bommelId) {
}
