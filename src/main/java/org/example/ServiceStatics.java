package org.example;

public record ServiceStatics(
    int publishedPriceCount,
    int activeBatchCount,
    int stagedRecordCount

) {

  public String summary() {
    return String.format("""
        Service Statistics:
        - Published Prices: %d
        - Active Batches: %d
        - Staged Records: %d
        """, publishedPriceCount, activeBatchCount, stagedRecordCount);
  }
}
