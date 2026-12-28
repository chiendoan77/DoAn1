package com.doan1.backup.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import software.amazon.awssdk.http.*;

/**
 * In-memory transport below the real S3 client. No socket, disk, env credentials or request logs.
 */
final class R2TestBucket implements SdkHttpClient {
  record Item(byte[] bytes, String etag, Map<String, String> metadata) {}

  final Map<String, Item> objects = new TreeMap<>();
  String reader = "reader-one";
  int requests, manifestWrites;
  static final List<String> LOCKED =
      List.of("binlogs/", "full/", "verification/", "metadata/doan1-full-");

  @Override
  public void close() {}

  @Override
  public ExecutableHttpRequest prepareRequest(HttpExecuteRequest call) {
    return new ExecutableHttpRequest() {
      @Override
      public void abort() {}

      @Override
      public HttpExecuteResponse call() throws IOException {
        return handle(call);
      }
    };
  }

  private HttpExecuteResponse handle(HttpExecuteRequest call) throws IOException {
    requests++;
    var req = call.httpRequest();
    String auth = req.firstMatchingHeader("Authorization").orElseThrow();
    boolean writer = auth.contains("Credential=writer/");
    String path = req.encodedPath();
    String method = req.method().name();
    boolean read = method.equals("GET") || method.equals("HEAD");
    if (!"fixture.invalid".equals(req.host())
        || !path.startsWith("/fixture")
        || !writer && (!read || !auth.contains("Credential=" + reader + "/"))) {
      return response(403, null, false);
    }
    if (req.rawQueryParameters().containsKey("list-type")) {
      String prefix = req.rawQueryParameters().get("prefix").getFirst();
      StringBuilder xml = new StringBuilder("<ListBucketResult><IsTruncated>false</IsTruncated>");
      objects.forEach(
          (key, item) -> {
            if (key.startsWith(prefix))
              xml.append("<Contents><Key>")
                  .append(key)
                  .append("</Key><Size>")
                  .append(item.bytes().length)
                  .append("</Size><LastModified>2026-12-26T19:46:00Z</LastModified></Contents>");
          });
      return response(
          200,
          new Item(
              xml.append("</ListBucketResult>").toString().getBytes(StandardCharsets.UTF_8),
              "list",
              Map.of()),
          true);
    }
    String key = path.substring("/fixture/".length());
    var current = objects.get(key);
    if (read) return response(current == null ? 404 : 200, current, method.equals("GET"));
    if (current != null && LOCKED.stream().anyMatch(key::startsWith))
      return response(403, null, false);
    if (method.equals("DELETE")) {
      objects.remove(key);
      return response(204, null, false);
    }
    if (!method.equals("PUT")) throw new AssertionError("Unexpected fixture operation");
    if (current == null
        ? !"*".equals(req.firstMatchingHeader("If-None-Match").orElse(""))
        : !current.etag().equals(req.firstMatchingHeader("If-Match").orElse("")))
      return response(412, null, false);
    Map<String, String> metadata = new TreeMap<>();
    req.headers()
        .forEach(
            (name, values) -> {
              if (name.startsWith("x-amz-meta-")) metadata.put(name, values.getFirst());
            });
    byte[] bytes;
    try (var stream = call.contentStreamProvider().orElseThrow().newStream()) {
      bytes = stream.readAllBytes();
    }
    // The small fixtures fit in a single signed AWS transfer chunk.
    if (req.firstMatchingHeader("x-amz-decoded-content-length").isPresent()) {
      int length =
          Integer.parseInt(req.firstMatchingHeader("x-amz-decoded-content-length").orElseThrow());
      if (bytes.length > length) {
        int offset = new String(bytes, StandardCharsets.ISO_8859_1).indexOf("\r\n") + 2;
        bytes = Arrays.copyOfRange(bytes, offset, offset + length);
      }
    }
    objects.put(key, new Item(bytes, "\"version-" + requests + "\"", metadata));
    if (key.equals(ArchiveGuard.MANIFEST)) manifestWrites++;
    return response(200, null, false);
  }

  private HttpExecuteResponse response(int status, Item item, boolean body) {
    var response = SdkHttpResponse.builder().statusCode(status);
    byte[] bytes = body && item != null ? item.bytes() : new byte[0];
    if (item != null) {
      response.putHeader("Content-Length", Integer.toString(item.bytes().length));
      response.putHeader("Last-Modified", "Sat, 26 Dec 2026 19:46:00 GMT");
      response.putHeader("ETag", item.etag());
      item.metadata().forEach((k, v) -> response.putHeader(k, v));
    }
    return HttpExecuteResponse.builder()
        .response(response.build())
        .responseBody(AbortableInputStream.create(new ByteArrayInputStream(bytes)))
        .build();
  }
}
