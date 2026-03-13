package org.example;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Comprehensive test class for all Price Service operations. Tests all functionality demonstrated
 * in Main.java.
 */
public class PriceServiceTest {

  private PriceService service;

  @BeforeEach
  void setUp() {
    service = new PriceService();
  }

  @Test
  @DisplayName("1. Basic Batch Upload - Should upload and retrieve prices")
  void testBasicBatchUpload() {
    // Start a batch
    String batchId = service.startBatch();
    assertNotNull(batchId);
    assertTrue(batchId.startsWith("batch-"));

    // Upload prices
    List<PriceRecord> records = List.of(
        new PriceRecord("Apple", Instant.now(), 150.25),
        new PriceRecord("Google", Instant.now(), 2800.50),
        new PriceRecord("Microsoft", Instant.now(), 380.75)
    );

    service.uploadPrices(batchId, records);

    // Complete the batch
    service.completeBatch(batchId);

    // Retrieve prices
    Map<String, PriceRecord> prices = service.getLatestPrices(
        List.of("Apple", "Google", "Microsoft")
    );

    assertEquals(3, prices.size());
    assertEquals(150.25, prices.get("Apple").payload());
    assertEquals(2800.50, prices.get("Google").payload());
    assertEquals(380.75, prices.get("Microsoft").payload());
  }

  @Test
  @DisplayName("2. Latest-Value Semantics - Newer price should override older")
  void testLatestValueSemantics() {
    Instant older = Instant.now().minusSeconds(60);
    Instant newer = Instant.now();

    // Upload older price
    String batch1 = service.startBatch();
    service.uploadPrices(batch1, List.of(
        new PriceRecord("Tesla", older, 200.00)
    ));
    service.completeBatch(batch1);

    // Verify older price
    Map<String, PriceRecord> prices = service.getLatestPrices(List.of("Tesla"));
    assertEquals(200.00, prices.get("Tesla").payload());

    // Upload newer price
    String batch2 = service.startBatch();
    service.uploadPrices(batch2, List.of(
        new PriceRecord("Tesla", newer, 245.30)
    ));
    service.completeBatch(batch2);

    // Verify newer price wins
    prices = service.getLatestPrices(List.of("Tesla"));
    assertEquals(245.30, prices.get("Tesla").payload());
    assertEquals(newer, prices.get("Tesla").asOf());
  }

  @Test
  @DisplayName("3. Consumer Isolation - Incomplete batches should not be visible")
  void testConsumerIsolation() {
    // Start batch but don't complete
    String batchId = service.startBatch();
    service.uploadPrices(batchId, List.of(
        new PriceRecord("Amazon", Instant.now(), 3200.00)
    ));
    // Should not see incomplete batch
    Map<String, PriceRecord> prices = service.getLatestPrices(List.of("Amazon"));
    assertFalse(prices.containsKey("Amazon"), "Incomplete batch should not be visible");
    assertTrue(prices.isEmpty());
    // Complete batch
    service.completeBatch(batchId);
    // Now should see it
    prices = service.getLatestPrices(List.of("Amazon"));
    assertTrue(prices.containsKey("Amazon"), "Completed batch should be visible");
    assertEquals(3200.00, prices.get("Amazon").payload());
  }

  @Test
  @DisplayName("4. Batch Cancellation - Cancelled batch should be discarded")
  void testBatchCancellation() {
    // Start batch
    String batchId = service.startBatch();
    service.uploadPrices(batchId, List.of(
        new PriceRecord("Netflix", Instant.now(), 450.00)
    ));

    // Cancel instead of completing
    service.cancelBatch(batchId);

    // Should not see cancelled batch
    Map<String, PriceRecord> prices = service.getLatestPrices(List.of("Netflix"));
    assertFalse(prices.containsKey("Netflix"), "Cancelled batch should not be visible");
    assertTrue(prices.isEmpty());
  }

  @Test
  @DisplayName("5. Multiple Instruments - Should handle multiple instruments in one batch")
  void testMultipleInstruments() {
    String batchId = service.startBatch();

    // Upload multiple instruments
    List<PriceRecord> records = List.of(
        new PriceRecord("META", Instant.now(), 325.50),
        new PriceRecord("NVDA", Instant.now(), 495.75),
        new PriceRecord("AMD", Instant.now(), 125.30),
        new PriceRecord("INTC", Instant.now(), 45.20)
    );
    service.uploadPrices(batchId, records);
    service.completeBatch(batchId);
    // Retrieve all
    Map<String, PriceRecord> prices = service.getLatestPrices(
        List.of("META", "NVDA", "AMD", "INTC")
    );
    assertEquals(4, prices.size());
    assertEquals(325.50, prices.get("META").payload());
    assertEquals(495.75, prices.get("NVDA").payload());
    assertEquals(125.30, prices.get("AMD").payload());
    assertEquals(45.20, prices.get("INTC").payload());
  }

  @Test
  @DisplayName("6. Parallel Uploads - Should handle multiple chunks in same batch")
  void testParallelUploads() {
    String batchId = service.startBatch();

    // Upload multiple chunks
    List<PriceRecord> chunk1 = List.of(
        new PriceRecord("STOCK-1", Instant.now(), 100.0),
        new PriceRecord("STOCK-2", Instant.now(), 200.0)
    );

    List<PriceRecord> chunk2 = List.of(
        new PriceRecord("STOCK-3", Instant.now(), 300.0),
        new PriceRecord("STOCK-4", Instant.now(), 400.0)
    );

    List<PriceRecord> chunk3 = List.of(
        new PriceRecord("STOCK-5", Instant.now(), 500.0),
        new PriceRecord("STOCK-6", Instant.now(), 600.0)
    );

    // Upload all chunks
    service.uploadPrices(batchId, chunk1);
    service.uploadPrices(batchId, chunk2);
    service.uploadPrices(batchId, chunk3);

    // Complete batch
    service.completeBatch(batchId);

    // Retrieve all
    Map<String, PriceRecord> prices = service.getLatestPrices(
        List.of("STOCK-1", "STOCK-2", "STOCK-3", "STOCK-4", "STOCK-5", "STOCK-6")
    );

    assertEquals(6, prices.size());
    assertEquals(100.0, prices.get("STOCK-1").payload());
    assertEquals(200.0, prices.get("STOCK-2").payload());
    assertEquals(300.0, prices.get("STOCK-3").payload());
    assertEquals(400.0, prices.get("STOCK-4").payload());
    assertEquals(500.0, prices.get("STOCK-5").payload());
    assertEquals(600.0, prices.get("STOCK-6").payload());
  }

  @Test
  @DisplayName("7. Service Statistics - Should return correct statistics")
  void testServiceStatistics() {
    // Initially empty
    ServiceStatics stats = service.getStats();
    assertEquals(0, stats.publishedPriceCount());
    assertEquals(0, stats.activeBatchCount());
    assertEquals(0, stats.stagedRecordCount());

    // Start a batch
    String batchId1 = service.startBatch();
    stats = service.getStats();
    assertEquals(1, stats.activeBatchCount());

    // Upload some records
    service.uploadPrices(batchId1, List.of(
        new PriceRecord("Apple", Instant.now(), 150.0),
        new PriceRecord("Google", Instant.now(), 2800.0)
    ));

    stats = service.getStats();
    assertEquals(1, stats.activeBatchCount());
    assertEquals(2, stats.stagedRecordCount());

    // Complete batch
    service.completeBatch(batchId1);

    stats = service.getStats();
    assertEquals(2, stats.publishedPriceCount());
    assertEquals(0, stats.activeBatchCount());
    assertEquals(0, stats.stagedRecordCount());

    // Start another batch
    String batchId2 = service.startBatch();
    service.uploadPrices(batchId2, List.of(
        new PriceRecord("Microsoft", Instant.now(), 380.0)
    ));

    stats = service.getStats();
    assertEquals(2, stats.publishedPriceCount());
    assertEquals(1, stats.activeBatchCount());
    assertEquals(1, stats.stagedRecordCount());
  }

  @Test
  @DisplayName("8. Error Handling - Should throw exception for invalid operations")
  void testErrorHandling() {
    // Cannot upload to non-existent batch
    assertThrows(IllegalStateException.class, () -> {
      service.uploadPrices("invalid-batch", List.of(
          new PriceRecord("Apple", Instant.now(), 150.0)
      ));
    });

    // Cannot complete non-existent batch
    assertThrows(IllegalStateException.class, () -> {
      service.completeBatch("invalid-batch");
    });

    // Cannot cancel non-existent batch
    assertThrows(IllegalStateException.class, () -> {
      service.cancelBatch("invalid-batch");
    });

    // Cannot complete already completed batch
    String batchId = service.startBatch();
    service.completeBatch(batchId);
    assertThrows(IllegalStateException.class, () -> {
      service.completeBatch(batchId);
    });
  }

  @Test
  @DisplayName("9. Empty Queries - Should handle empty and non-existent IDs")
  void testEmptyQueries() {
    // Empty query
    Map<String, PriceRecord> prices = service.getLatestPrices(List.of());
    assertTrue(prices.isEmpty());

    // Non-existent IDs
    prices = service.getLatestPrices(List.of("NONEXISTENT1", "NONEXISTENT2"));
    assertTrue(prices.isEmpty());

    // Mix of existent and non-existent
    String batchId = service.startBatch();
    service.uploadPrices(batchId, List.of(
        new PriceRecord("Apple", Instant.now(), 150.0)
    ));
    service.completeBatch(batchId);

    prices = service.getLatestPrices(List.of("Apple", "NONEXISTENT"));
    assertEquals(1, prices.size());
    assertTrue(prices.containsKey("Apple"));
    assertFalse(prices.containsKey("NONEXISTENT"));
  }

  @Test
  @DisplayName("10. Duplicate IDs in Same Batch - Should keep latest by timestamp")
  void testDuplicateIdsInSameBatch() {
    Instant time1 = Instant.now().minusSeconds(10);
    Instant time2 = Instant.now().minusSeconds(5);
    Instant time3 = Instant.now();

    String batchId = service.startBatch();

    // Upload same ID multiple times with different timestamps
    service.uploadPrices(batchId, List.of(
        new PriceRecord("Apple", time1, 100.0)
    ));

    service.uploadPrices(batchId, List.of(
        new PriceRecord("Apple", time3, 150.0)
    ));

    service.uploadPrices(batchId, List.of(
        new PriceRecord("Apple", time2, 125.0)
    ));

    service.completeBatch(batchId);

    // Should have the one with latest timestamp
    Map<String, PriceRecord> prices = service.getLatestPrices(List.of("Apple"));
    assertEquals(150.0, prices.get("Apple").payload());
    assertEquals(time3, prices.get("Apple").asOf());
  }

  @Test
  @DisplayName("11. Multiple Batches - Should handle sequential batches correctly")
  void testMultipleBatches() {
    // Batch 1
    String batch1 = service.startBatch();
    service.uploadPrices(batch1, List.of(
        new PriceRecord("Apple", Instant.now(), 150.0)
    ));
    service.completeBatch(batch1);

    // Batch 2
    String batch2 = service.startBatch();
    service.uploadPrices(batch2, List.of(
        new PriceRecord("Google", Instant.now(), 2800.0)
    ));
    service.completeBatch(batch2);

    // Batch 3
    String batch3 = service.startBatch();
    service.uploadPrices(batch3, List.of(
        new PriceRecord("Microsoft", Instant.now(), 380.0)
    ));
    service.completeBatch(batch3);

    // All should be available
    Map<String, PriceRecord> prices = service.getLatestPrices(
        List.of("Apple", "Google", "Microsoft")
    );

    assertEquals(3, prices.size());
    assertEquals(150.0, prices.get("Apple").payload());
    assertEquals(2800.0, prices.get("Google").payload());
    assertEquals(380.0, prices.get("Microsoft").payload());
  }

}
