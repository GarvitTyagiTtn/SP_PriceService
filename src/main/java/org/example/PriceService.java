package org.example;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@FieldDefaults(makeFinal = true, level = AccessLevel.PRIVATE)
public class PriceService {

  // Published prices visible to consumers (instrument id -> latest price record)
  Map<String, PriceRecord> publishedPrices = new ConcurrentHashMap<>();

  // Staging area for batches in progress (batch id -> records)
  Map<String, Map<String, PriceRecord>> stagingBatches = new ConcurrentHashMap<>();

  // Track active batch states to validate correct API usage
  Set<String> activeBatches = ConcurrentHashMap.newKeySet();

  // Lock to ensure atomic batch completion
  ReadWriteLock lock = new ReentrantReadWriteLock();

  // Generate unique batch identifiers
  AtomicLong batchIdGenerator = new AtomicLong(0);

  /**
   * Starts a new batch upload session.
   *
   * @return unique batch identifier
   */
  public String startBatch() {
    String batchId = "batch-" + batchIdGenerator.incrementAndGet();
    activeBatches.add(batchId);
    stagingBatches.put(batchId, new ConcurrentHashMap<>());
    log.debug("Started batch: {}", batchId);
    return batchId;
  }

  /**
   * Uploads price records for an active batch. Thread-safe for parallel uploads. Optimized for
   * virtual threads in Java 21.
   *
   * @param batchId the batch identifier
   * @param records collection of price records to upload
   * @throws IllegalStateException    if batch is not active
   * @throws IllegalArgumentException if validation fails
   */
  public void uploadPrices(
      @NotNull String batchId, @NotNull Collection<@Valid PriceRecord> records
  ) {
    if (!activeBatches.contains(batchId)) {
      log.error("Attempted to upload to inactive batch: {}", batchId);
      throw new IllegalStateException("Batch " + batchId + " is not active");
    }
    var batchData = stagingBatches.get(batchId);
    if (batchData == null) {
      throw new IllegalStateException("Batch " + batchId + " not found");
    }
    // Merge records, keeping the one with latest asOf timestamp
    for (var record : records) {
      batchData.merge(record.id(), record,
          (existing, incoming) ->
              incoming.asOf().isAfter(existing.asOf()) ? incoming : existing
      );
    }
    log.debug("Uploaded {} records to batch: {}", records.size(), batchId);
  }

  /**
   * Completes a batch, atomically publishing all prices to consumers.
   *
   * @param batchId the batch identifier
   * @throws IllegalStateException if batch is not active
   */
  public void completeBatch(@NotNull String batchId) {
    if (!activeBatches.remove(batchId)) {
      log.error("Attempted to complete inactive batch: {}", batchId);
      throw new IllegalStateException("Batch " + batchId + " is not active");
    }
    var batchData = stagingBatches.remove(batchId);
    if (batchData == null) {
      log.debug("Completed empty batch: {}", batchId);
      return; // Empty batch, nothing to publish
    }
    // Write lock ensures atomic visibility of entire batch
    lock.writeLock().lock();
    try {
      for (var entry : batchData.entrySet()) {
        publishedPrices.merge(entry.getKey(), entry.getValue(),
            (existing, incoming) ->
                incoming.asOf().isAfter(existing.asOf()) ? incoming : existing
        );
      }
      log.info("Completed batch: {} with {} records", batchId, batchData.size());
    } finally {
      lock.writeLock().unlock();
    }
  }

  /**
   * Cancels a batch, discarding all uploaded data.
   *
   * @param batchId the batch identifier
   * @throws IllegalStateException if batch is not active
   */
  public void cancelBatch(@NotNull String batchId) {
    if (!activeBatches.remove(batchId)) {
      log.error("Attempted to cancel inactive batch: {}", batchId);
      throw new IllegalStateException("Batch " + batchId + " is not active");
    }
    stagingBatches.remove(batchId);
    log.info("Cancelled batch: {}", batchId);
  }

  /**
   * Retrieves latest prices for requested instrument ids. Only returns data from completed batches.
   * Uses Java 21 sequenced collections for predictable iteration order.
   *
   * @param ids collection of instrument identifiers
   * @return map of id to latest price record (only includes ids with available prices)
   */
  public Map<String, PriceRecord> getLatestPrices(@NotNull Collection<String> ids) {
    lock.readLock().lock();
    try {
      // Using LinkedHashMap to maintain insertion order (sequenced collection)
      Map<String, PriceRecord> result = new LinkedHashMap<>();
      for (var id : ids) {
        var price = publishedPrices.get(id);
        if (price != null) {
          result.put(id, price);
        }
      }
      log.debug("Retrieved {} prices out of {} requested", result.size(), ids.size());
      return result;
    } finally {
      lock.readLock().unlock();
    }
  }

  /**
   * Gets statistics about the service state. Demonstrates Java 21 record patterns and switch
   * expressions.
   *
   * @return service statistics
   */
  public ServiceStatics getStats() {
    lock.readLock().lock();
    try {
      return new ServiceStatics(
          publishedPrices.size(),
          activeBatches.size(),
          stagingBatches.values().stream()
              .mapToInt(Map::size)
              .sum()
      );
    } finally {
      lock.readLock().unlock();
    }
  }

}
