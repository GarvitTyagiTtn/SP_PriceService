package org.example;

import jakarta.validation.constraints.NotBlank;
import java.time.Instant;

public record PriceRecord(
    @NotBlank(message = "Instrument Id cannot be blank")
    String id,
    @NotBlank(message = "AsOf cannot be blank")
    Instant asOf,
    @NotBlank(message = "Payload cannot be blank")
    Object payload
) {

  /**
   * Compact canonical constructor with validation.
   */
  public PriceRecord {
    // Validation is handled by Jakarta Bean Validation annotations
    // Additional custom validation can be added here if needed
    if (id != null && id.isBlank()) {
      throw new IllegalArgumentException("Instrument ID cannot be blank");
    }
    if (asOf == null) {
      throw new IllegalArgumentException("AsOf timestamp cannot be null");
    }
    if (payload == null) {
      throw new IllegalArgumentException("Payload cannot be null");
    }
  }

  public Boolean isNewerThan(PriceRecord other) {
    return switch (other) {
      case null -> true;
      case PriceRecord(String otherId, Instant otherAsOf, Object otherPayload) when this.id.equals(
          otherId) -> this.asOf.isAfter(otherAsOf);
      default -> false;
    };
  }

  public String toFormattedString() {
    return """
        PriceRecord {
                       id: '\\{id}',
                       asOf: \\{asOf},
                       payload: \\{payload}
        """;
  }
}
