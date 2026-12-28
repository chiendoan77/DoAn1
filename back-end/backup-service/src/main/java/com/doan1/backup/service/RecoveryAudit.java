package com.doan1.backup.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** One restore invocation. The marker path is shared by all contenders for the target UUID. */
public final class RecoveryAudit {
  private final Path marker;
  private boolean incomplete;

  public RecoveryAudit(Path marker) {
    this.marker = marker;
  }

  public boolean incomplete() {
    return incomplete;
  }

  void begin(RecoveryPlanner.Plan plan) throws IOException {
    // Only the process that created the marker owns the attempt, even for identical plans.
    try (var writer = Files.newBufferedWriter(marker, StandardOpenOption.CREATE_NEW)) {
      incomplete = true;
      writer.write("INCOMPLETE " + plan.backupId() + " " + plan.planId() + "\n");
    }
  }

  void verified(RecoveryPlanner.Plan plan) throws IOException {
    if (!incomplete) throw new IllegalStateException("No active import attempt.");
    Files.writeString(
        marker,
        "STRUCTURE_VERIFIED "
            + plan.backupId()
            + " "
            + plan.planId()
            + (plan.replay() == null
                ? ""
                : " PITR " + plan.replay().stopFile() + ":" + plan.replay().stopPosition())
            + "\n",
        StandardOpenOption.APPEND);
    incomplete = false;
  }
}
