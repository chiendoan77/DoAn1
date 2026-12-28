package com.doan1.backup.service;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;

/** Short-lived worker files only. Audit, recovery holds and history live outside work/. */
record BackupWorkspace(Path directory) implements AutoCloseable {
  private static final String MARKER = ".backup-worker";

  static void privateDirectory(Path path) throws IOException {
    Files.createDirectories(path);
    if (!Files.isDirectory(path, NOFOLLOW_LINKS)) throw new IOException("Unsafe backup directory");
    var attributes = Files.getFileAttributeView(path, PosixFileAttributeView.class, NOFOLLOW_LINKS);
    if (attributes != null) attributes.setPermissions(PosixFilePermissions.fromString("rwx------"));
  }

  static BackupWorkspace create(Path work) throws IOException {
    if (!Files.isDirectory(work, NOFOLLOW_LINKS)) throw new IOException("Unsafe work directory");
    Path directory = Files.createTempDirectory(work, "job-");
    privateDirectory(directory);
    Files.createFile(directory.resolve(MARKER));
    return new BackupWorkspace(directory);
  }

  // Only after acquiring the worker file lock. Never sweep other files or follow links.
  static void cleanAbandoned(Path work) throws IOException {
    if (!Files.isDirectory(work, NOFOLLOW_LINKS)) throw new IOException("Unsafe work directory");
    if (!Files.notExists(work.resolveSibling("recovery-investigation.lock"), NOFOLLOW_LINKS))
      return;
    try (var entries = Files.newDirectoryStream(work, "job-*")) {
      for (Path directory : entries) {
        if (directory.getFileName().toString().matches("job-[0-9]+")
            && Files.isDirectory(directory, NOFOLLOW_LINKS)
            && Files.isRegularFile(directory.resolve(MARKER), NOFOLLOW_LINKS)) {
          new BackupWorkspace(directory).close();
        }
      }
    }
  }

  @Override
  public void close() throws IOException {
    Path marker = directory.resolve(MARKER);
    try (var files = Files.newDirectoryStream(directory)) {
      for (Path file : files) {
        if (!file.equals(marker)) Files.deleteIfExists(file);
      }
    }
    Files.deleteIfExists(marker);
    Files.delete(directory);
  }
}
