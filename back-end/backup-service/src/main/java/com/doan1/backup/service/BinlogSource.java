package com.doan1.backup.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** Only files indexed by this MySQL server, bounded by its committed position. */
record BinlogSource(String uuid, List<Path> closed, Path active, long position) {
  static String identity(MysqlClient mysql, Path directory) throws IOException {
    String uuid = mysql.query("SELECT @@server_uuid");
    var config = new Properties();
    try (var in = Files.newInputStream(directory.resolve("auto.cnf"), LinkOption.NOFOLLOW_LINKS)) {
      config.load(in);
    }
    if (!uuid.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")
        || !uuid.equals(config.getProperty("server-uuid")))
      throw new IllegalStateException("SOURCE_HISTORY_UNCERTAIN");
    return uuid;
  }

  static BinlogSource read(MysqlClient mysql, Path directory) throws IOException {
    String uuid = identity(mysql, directory);
    String[] current = mysql.query("SHOW MASTER STATUS").split("\\t");
    if (current.length < 2 || !BackupService.BINLOG_NAME.matcher(current[0]).matches())
      throw invalid();
    long position = Long.parseLong(current[1]);
    List<Path> files = new ArrayList<>();
    for (String line : mysql.query("SHOW BINARY LOGS").lines().toList()) {
      String[] parts = line.split("\\t");
      if (parts.length < 2
          || !BackupService.BINLOG_NAME.matcher(parts[0]).matches()
          || (!files.isEmpty()
              && parts[0].compareTo(files.getLast().getFileName().toString()) <= 0))
        throw invalid();
      Path file = directory.resolve(parts[0]);
      if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw invalid();
      long length = Long.parseLong(parts[1]);
      if (length < 4
          || (parts[0].equals(current[0])
              ? position < 4 || position > length || position > Files.size(file)
              : Files.size(file) != length)) throw invalid();
      files.add(file);
    }
    if (files.isEmpty() || !files.getLast().getFileName().toString().equals(current[0]))
      throw invalid();
    Path active = files.removeLast();
    return new BinlogSource(uuid, List.copyOf(files), active, position);
  }

  String firstName() {
    return (closed.isEmpty() ? active : closed.getFirst()).getFileName().toString();
  }

  void requireSameActive(BinlogSource refreshed) {
    if (!uuid.equals(refreshed.uuid)
        || !active.equals(refreshed.active)
        || position > refreshed.position
        || !closed.equals(refreshed.closed)) throw invalid();
  }

  private static IllegalStateException invalid() {
    return new IllegalStateException("BINLOG_INDEX_CHANGED_OR_UNAVAILABLE");
  }
}
