package org.example;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class Main {

  public static void main(String[] args) {
    PriceService service = new PriceService();

    System.out.println("=== Price Service Demo ===\n");

    // 1. Basic batch upload
    System.out.println("1. Basic Batch Upload:");
    basicBatchUpload(service);

    // 2. Latest-value semantics
    System.out.println("\n2. Latest-Value Semantics (newer price wins):");
    latestValueDemo(service);

    // 3. Consumer isolation
    System.out.println("\n3. Consumer Isolation (incomplete batches not visible):");
    consumerIsolationDemo(service);

    // 4. Batch cancellation
    System.out.println("\n4. Batch Cancellation:");
    batchCancellationDemo(service);

    // 5. Multiple instruments
    System.out.println("\n5. Multiple Instruments:");
    multipleInstrumentsDemo(service);

    // 6. Parallel uploads
    System.out.println("\n6. Parallel Uploads:");
    parallelUploadsDemo(service);

    // 7. Service statistics
    System.out.println("\n7. Service Statistics:");
    var stats = service.getStats();
    System.out.println(stats.summary());

    System.out.println("\n=== Demo Complete ===");
  }

  /**
   * Demonstrates basic batch upload and retrieval.
   */
  private static void basicBatchUpload(PriceService service) {
    // Start a batch
    String batchId = service.startBatch();
    System.out.println("Started batch: " + batchId);

    // Upload prices
    List<PriceRecord> records = List.of(
        new PriceRecord("Apple", Instant.now(), 150.25),
        new PriceRecord("Google", Instant.now(), 2800.50),
        new PriceRecord("Microsoft", Instant.now(), 380.75)
    );

    service.uploadPrices(batchId, records);
    System.out.println("Uploaded " + records.size() + " records");

    // Complete the batch
    service.completeBatch(batchId);
    System.out.println("Completed batch: " + batchId);

    // Retrieve prices
    Map<String, PriceRecord> prices = service.getLatestPrices(
        List.of("Apple", "Google", "Microsoft")
    );

    System.out.println("Retrieved prices:");
    prices.forEach((id, record) ->
        System.out.println("  " + id + ": " + record.payload())
    );
  }

  /**
   * Demonstrates that newer prices override older ones based on timestamp.
   */
  private static void latestValueDemo(PriceService service) {
    Instant older = Instant.now().minusSeconds(60);
    Instant newer = Instant.now();

    // Upload older price
    String batch1 = service.startBatch();
    service.uploadPrices(batch1, List.of(
        new PriceRecord("Tesla", older, 200.00)
    ));
    service.completeBatch(batch1);
    System.out.println("Uploaded older price: Tesla = 200.00 at " + older);

    // Upload newer price
    String batch2 = service.startBatch();
    service.uploadPrices(batch2, List.of(
        new PriceRecord("Tesla", newer, 245.30)
    ));
    service.completeBatch(batch2);
    System.out.println("Uploaded newer price: Tesla = 245.30 at " + newer);

    // Retrieve - should get newer price
    Map<String, PriceRecord> prices = service.getLatestPrices(List.of("Tesla"));
    System.out.println("Latest price: Tesla = " + prices.get("Tesla").payload() + " (newer wins)");
  }

  /**
   * Demonstrates that consumers don't see incomplete batches.
   */
  private static void consumerIsolationDemo(PriceService service) {
    // Start batch but don't complete
    String batchId = service.startBatch();
    service.uploadPrices(batchId, List.of(
        new PriceRecord("Amazon", Instant.now(), 3200.00)
    ));
    System.out.println("Started batch and uploaded Amazon price");

    // Try to retrieve - should not see it
    Map<String, PriceRecord> prices = service.getLatestPrices(List.of("Amazon"));
    System.out.println("Before completion: Amazon visible? " + prices.containsKey("Amazon"));

    // Complete batch
    service.completeBatch(batchId);

    // Now retrieve - should see it
    prices = service.getLatestPrices(List.of("Amazon"));
    System.out.println("After completion: Amazon visible? " + prices.containsKey("Amazon"));
    if (prices.containsKey("Amazon")) {
      System.out.println("  Amazon = " + prices.get("Amazon").payload());
    }
  }

  /**
   * Demonstrates batch cancellation.
   */
  private static void batchCancellationDemo(PriceService service) {
    // Start batch
    String batchId = service.startBatch();
    service.uploadPrices(batchId, List.of(
        new PriceRecord("Netflix", Instant.now(), 450.00)
    ));
    System.out.println("Started batch and uploaded Netflix price");

    // Cancel instead of completing
    service.cancelBatch(batchId);
    System.out.println("Cancelled batch: " + batchId);

    // Try to retrieve - should not see it
    Map<String, PriceRecord> prices = service.getLatestPrices(List.of("Netflix"));
    System.out.println("After cancellation: Netflix visible? " + prices.containsKey("Netflix"));
  }

  /**
   * Demonstrates handling multiple instruments in one batch.
   */
  private static void multipleInstrumentsDemo(PriceService service) {
    String batchId = service.startBatch();

    // Upload multiple instruments
    List<PriceRecord> records = List.of(
        new PriceRecord("Facebook", Instant.now(), 325.50),
        new PriceRecord("NVDA", Instant.now(), 495.75),
        new PriceRecord("AMD", Instant.now(), 125.30),
        new PriceRecord("INTC", Instant.now(), 45.20)
    );

    service.uploadPrices(batchId, records);
    service.completeBatch(batchId);

    System.out.println("Uploaded " + records.size() + " instruments");

    // Retrieve all
    Map<String, PriceRecord> prices = service.getLatestPrices(
        List.of("Facebook", "NVDA", "AMD", "INTC")
    );

    System.out.println("Retrieved prices:");
    prices.forEach((id, record) ->
        System.out.println("  " + id + ": " + record.payload())
    );
  }

  /**
   * Demonstrates parallel uploads within a batch.
   */
  private static void parallelUploadsDemo(PriceService service) {
    String batchId = service.startBatch();

    // Simulate parallel uploads with multiple chunks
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

    // Upload chunks (in real scenario, these would be parallel threads)
    service.uploadPrices(batchId, chunk1);
    service.uploadPrices(batchId, chunk2);
    service.uploadPrices(batchId, chunk3);

    System.out.println("Uploaded 3 chunks (6 records total)");

    // Complete batch - all become visible atomically
    service.completeBatch(batchId);

    // Retrieve all
    Map<String, PriceRecord> prices = service.getLatestPrices(
        List.of("STOCK-1", "STOCK-2", "STOCK-3", "STOCK-4", "STOCK-5", "STOCK-6")
    );

    System.out.println("All " + prices.size() + " records visible after completion");
  }

}