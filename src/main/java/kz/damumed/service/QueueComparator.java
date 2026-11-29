package kz.damumed.service;

import java.util.Comparator;
import kz.damumed.model.QueueEntry;

public final class QueueComparator implements Comparator<QueueEntry> {
  private static final Comparator<QueueEntry> ORDER =
      Comparator.comparingInt((QueueEntry e) -> e.urgency().priority())
          .thenComparing(QueueEntry::arrivedAt)
          .thenComparingLong(QueueEntry::id);

  public int compare(QueueEntry a, QueueEntry b) {
    return ORDER.compare(a, b);
  }
}
