import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsExchange;
import com.sun.net.httpserver.HttpsServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;

/** A read-only S3 test double. No provider credentials, remote requests or write APIs. */
public class ReadOnlyBucket {
  private static final Path ROOT = Path.of("/bucket");
  private static final String PREFIX = "/drill-only/";

  public static void main(String[] args) throws Exception {
    char[] password = "changeit".toCharArray(); // Ephemeral fixture TLS only.
    var store = KeyStore.getInstance(ROOT.resolve("server.p12").toFile(), password);
    var keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
    keys.init(store, password);
    var tls = SSLContext.getInstance("TLS");
    tls.init(keys.getKeyManagers(), null, null);
    var server = HttpsServer.create(new InetSocketAddress(8443), 0);
    server.setHttpsConfigurator(new HttpsConfigurator(tls));
    server.createContext("/", exchange -> serve((HttpsExchange) exchange));
    server.start();
  }

  private static void serve(HttpsExchange request) throws IOException {
    long start = System.nanoTime();
    String method = request.getRequestMethod();
    String path = request.getRequestURI().getPath();
    String key = path.startsWith(PREFIX) ? path.substring(PREFIX.length()) : "";
    String logKey = "INVALID";
    try (request) {
      String auth = request.getRequestHeaders().getFirst("Authorization");
      if (!key.matches("(metadata/doan1-full-[0-9]{8}T[0-9]{6}Z[.]json|full/doan1-full-[0-9]{8}T[0-9]{6}Z[.]sql[.]gz|binlogs/doan1-bin[.][0-9]{6})")
          || !("GET".equals(method) || "HEAD".equals(method))
          || auth == null || !auth.contains("Credential=drill-read/")) {
        request.sendResponseHeaders(403, -1);
        return;
      }
      logKey = key;
      String fault = Files.readString(ROOT.resolve("scenario")).trim();
      boolean log = key.startsWith("binlogs/");
      boolean archive = key.startsWith("full/");
      if (fault.equals("unreadable") && archive && method.equals("GET")) {
        request.sendResponseHeaders(403, -1);
        return;
      }
      Path file = ROOT.resolve("objects").resolve(key);
      if ((log && fault.equals("full-only")) || fault.equals("omit-" + key) || !Files.isRegularFile(file)) {
        request.sendResponseHeaders(404, -1);
        return;
      }
      if (!log && (fault.equals("corrupt-gzip") || fault.equals("slow"))) {
        file = ROOT.resolve(fault).resolve(key);
      }
      byte[] body = Files.readAllBytes(file);
      if (fault.equals("changed") && key.startsWith("metadata/")) {
        body = java.util.Arrays.copyOf(body, body.length + 1);
        body[body.length - 1] = 32;
      }
      var headers = request.getResponseHeaders();
      if (log) {
        headers.set("x-amz-meta-sha256", digest(body));
        if (fault.equals("unknown-history")) {
          headers.set("x-amz-meta-source-uuid", "00000000-0000-4000-8000-000000000001");
        }
        if (fault.equals("wrong-sha")) body[42] ^= 1;
      }
      headers.set("Last-Modified", "Sat, 26 Dec 2026 00:00:00 GMT");
      headers.set("ETag", "\"" + digest(body) + "-1\"");
      headers.set("Content-Length", Integer.toString(body.length));
      request.sendResponseHeaders(200, method.equals("HEAD") ? -1 : body.length);
      if (method.equals("GET")) request.getResponseBody().write(body);
    } finally {
      System.out.printf("%s %s %d %d%n", method, logKey, request.getResponseCode(),
          (System.nanoTime() - start) / 1000);
    }
  }

  private static String digest(byte[] bytes) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    } catch (java.security.NoSuchAlgorithmException impossible) {
      throw new AssertionError(impossible);
    }
  }
}
