package com.doan1.backup.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class BackupLogBuffer {
  public enum Level {
    INFO,
    OK,
    WARN,
    FAIL
  }

  public enum Source {
    BACKUP,
    BINLOG,
    DRILL,
    COMPARE,
    SYSTEM
  }

  public record Entry(long seq, Instant timestamp, Level level, Source source, String message) {}

  private static final int LIMIT = 500;
  private static final int MESSAGE_LIMIT = 300;
  private static final Pattern SECRET_ASSIGNMENT =
      Pattern.compile(
          "(?i)(password|secret(?:[_ -]?access[_ -]?key)?|token|access[_ -]?key(?:[_ -]?id)?|api[_ -]?key|refresh[_ -]?token)"
              + "\\s*[=:]\\s*[^\\s,;]+");

  private final LinkedList<Entry> entries = new LinkedList<>();
  private final Clock clock;
  private long sequence;
  private Source lastSource;
  private Level lastLevel;
  private String lastBaseMessage;
  private int lastRepeatCount;
  private Consumer<Entry> onEntry = entry -> {};

  public synchronized void onEntry(Consumer<Entry> listener) {
    this.onEntry = listener;
  }

  @Autowired
  public BackupLogBuffer(Clock clock) {
    this.clock = clock;
  }

  public synchronized void append(Source source, Level level, String message) {
    String sanitized = sanitize(message);
    if (source == lastSource
        && level == lastLevel
        && sanitized.equals(lastBaseMessage)
        && !entries.isEmpty()) {
      lastRepeatCount++;
      Entry previous = entries.removeLast();
      entries.addLast(
          new Entry(
              previous.seq(),
              clock.instant(),
              level,
              source,
              lastBaseMessage + " (lặp lại x" + lastRepeatCount + ")"));
      onEntry.accept(entries.getLast());
      return;
    }

    sequence++;
    entries.addLast(new Entry(sequence, clock.instant(), level, source, sanitized));
    while (entries.size() > LIMIT) {
      entries.removeFirst();
    }
    lastSource = source;
    lastLevel = level;
    lastBaseMessage = sanitized;
    lastRepeatCount = 1;
    onEntry.accept(entries.getLast());
  }

  public synchronized List<Entry> entriesAfter(long after) {
    List<Entry> result = new ArrayList<>();
    for (Entry entry : entries) {
      if (entry.seq() > after) {
        result.add(entry);
      }
    }
    return result;
  }

  public synchronized long lastSeq() {
    return sequence;
  }

  public synchronized long bufferStartSeq() {
    return entries.isEmpty() ? 0 : entries.getFirst().seq();
  }

  private String sanitize(String message) {
    String value = message == null ? "" : message.replaceAll("[\\r\\n]+", " ");
    value = SECRET_ASSIGNMENT.matcher(value).replaceAll("$1=***");
    value = value.trim();
    if (value.length() > MESSAGE_LIMIT) {
      value = value.substring(0, MESSAGE_LIMIT);
    }
    return value;
  }
}
