package com.doan1.backup.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

/** MySQL 8.0 binlog v4, 19-byte common header and CRC32 trailer. Never retain row values. */
record BinlogEvent(
    int type, long server, long timestamp, long start, long end, int size, byte[] prefix) {
  private static final int HEADER = 19;
  private static final int CHECKSUM = 4;

  static BinlogEvent read(InputStream in, long start, long fileSize, byte[] scratch)
      throws IOException {
    return read(in, start, fileSize, scratch, false);
  }

  static BinlogEvent read(InputStream in, long start, long fileSize, byte[] scratch, boolean active)
      throws IOException {
    byte[] header = in.readNBytes(HEADER);
    long length = number(header, 9, 4);
    if (length < HEADER + CHECKSUM
        || start + length > fileSize
        || start + length != number(header, 13, 4)) throw invalid();
    int size = (int) (length - HEADER - CHECKSUM);
    if (size < 0) throw invalid();
    var crc = new CRC32();
    // MySQL calculates the format event checksum with LOG_EVENT_BINLOG_IN_USE_F cleared.
    if (active && start == 4 && header[4] == 15) header[17] &= ~1;
    crc.update(header);
    int type = header[4] & 255;
    int limit =
        switch (type) {
          case 2 -> 8192;
          case 30, 31, 32 -> 8;
          default -> 256;
        };
    byte[] prefix = in.readNBytes(Math.min(size, limit));
    crc.update(prefix);
    for (int left = size - prefix.length; left > 0; ) {
      int read = in.read(scratch, 0, Math.min(left, scratch.length));
      if (read <= 0) throw invalid();
      crc.update(scratch, 0, read);
      left -= read;
    }
    if (crc.getValue() != number(in.readNBytes(CHECKSUM), 0, 4)) throw invalid();
    return new BinlogEvent(
        type, number(header, 5, 4), number(header, 0, 4), start, start + length, size, prefix);
  }

  long number(int at, int length) {
    return number(prefix, at, length);
  }

  private static long number(byte[] bytes, int at, int length) {
    if (at < 0 || at + length > bytes.length) throw invalid();
    long value = 0;
    for (int i = length - 1; i >= 0; i--) value = (value << 8) | (bytes[at + i] & 255);
    return value;
  }

  String text(int at, int length) {
    if (at < 0 || length < 0 || at + length > prefix.length) throw invalid();
    return new String(prefix, at, length, StandardCharsets.ISO_8859_1);
  }

  // Anonymous GTID after SID/GNO, logical clock fields and 7-byte commit timestamp.
  // Reject replicated transactions with distinct original/immediate timestamps.
  long commitMicros() {
    long timestamp = number(42, 7);
    if (number(25, 1) != 2 || timestamp == 0 || timestamp >= (1L << 55)) throw invalid();
    return timestamp;
  }

  long transactionEnd() {
    int tag = (int) number(49, 1);
    long length =
        switch (tag) {
          case 252 -> number(50, 2);
          case 253 -> number(50, 3);
          case 254 -> number(50, 8);
          case 251, 255 -> throw invalid();
          default -> tag;
        };
    if (length <= end - start || length > 0xffffffffL) throw invalid();
    return start + length;
  }

  static IllegalStateException invalid() {
    return new IllegalStateException("INVALID_OR_UNSUPPORTED_BINLOG");
  }
}
