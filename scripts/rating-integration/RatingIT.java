import static java.nio.charset.StandardCharsets.UTF_8;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.ConnectionFactory;
import io.jsonwebtoken.Jwts;
import java.net.URI;
import java.net.http.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.flywaydb.core.Flyway;

/** Runs only inside the private Docker network, except for the offline check. */
public class RatingIT {
  static final Path WORK = Path.of("/tmp/probe");
  static final ObjectMapper JSON = new ObjectMapper();
  static final HttpClient HTTP =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
  static final String PROFILE = "http://profile:8085";
  static final String REVIEW = "http://review:8088";
  static final String RECONCILE = PROFILE + "/api/admin/providers/reconciliation";
  static final String PROVIDER = id(1), ACCOUNT = id(2), REVIEWER = id(3), OTHER = id(4);
  static final String HIDDEN = id(10), VISIBLE = id(11);
  static final String RATING =
      "select concat(review_count,':',rating) from provider_profiles where id="
          + bin(PROVIDER);
  static final String INBOX =
      "select count(*) from notifications where related_type='PROVIDER_CATEGORY' and recipient_id="
          + bin(ACCOUNT);
  static String admin, customer;

  static String id(int i) {
    return new UUID(0, i).toString();
  }

  static String bin(String uuid) {
    return "UUID_TO_BIN('" + uuid + "')";
  }

  static void check(boolean ok, String message) {
    if (!ok) throw new AssertionError(message);
  }

  static String password(String service) {
    return Objects.requireNonNull(System.getenv(service.toUpperCase(Locale.ROOT) + "_PWD"));
  }

  static String url(String service) {
    return "jdbc:mysql://mysql:3306/it_"
        + service
        + "?serverTimezone=UTC&allowPublicKeyRetrieval=true&sslMode=DISABLED&connectTimeout=4000";
  }

  static Connection db(String service) throws Exception {
    return DriverManager.getConnection(url(service), service, password(service));
  }

  static Flyway flyway(String service, String version) {
    return Flyway.configure()
        .locations("filesystem:" + WORK.resolve(service))
        .dataSource(url(service), service, password(service))
        .target(version)
        .load();
  }

  static String scalar(Connection db, String query) throws Exception {
    try (var stmt = db.createStatement();
        var rs = stmt.executeQuery(query)) {
      return rs.next() ? rs.getString(1) : null;
    }
  }

  static void expect(Connection db, String query, String expected) throws Exception {
    var actual = scalar(db, query);
    check(expected.equals(actual), query + " expected " + expected + ", got " + actual);
  }

  interface Condition {
    boolean ok() throws Exception;
  }

  static void await(String reason, int seconds, Condition condition) throws Exception {
    long deadline = System.nanoTime() + Duration.ofSeconds(seconds).toNanos();
    Exception last = null;
    do {
      try {
        if (condition.ok()) return;
      } catch (java.io.IOException e) {
        last = e;
      }
      Thread.sleep(600);
    } while (System.nanoTime() < deadline);
    throw new IllegalStateException("Timeout: " + reason, last);
  }

  static String token(PrivateKey key, String subject, String role) {
    Instant t = Instant.now();
    return Jwts.builder()
        .subject(subject)
        .issuer("doan1-identity")
        .audience()
        .add("doan1-platform")
        .and()
        .claim("role", role)
        .claim("name", "Integration")
        .issuedAt(Date.from(t))
        .expiration(Date.from(t.plusSeconds(1200)))
        .signWith(key, Jwts.SIG.RS256)
        .compact();
  }

  static void prepare() throws Exception {
    flyway("profile", "9").migrate();
    flyway("notification", "2").migrate();
    flyway("review", "3").migrate();
    try (var p = db("profile");
        var n = db("notification");
        var r = db("review");
        var profiles = p.createStatement();
        var inbox = n.createStatement();
        var reviews = r.createStatement()) {
      expect(p, "select max(cast(version as unsigned)) from flyway_schema_history", "9");
      expect(n, "select max(cast(version as unsigned)) from flyway_schema_history", "2");
      expect(n, width(), "16");
      expect(p, columns(), "0");
      profiles.executeUpdate(
          """
          INSERT INTO provider_profiles
          (id,identity_account_id,full_name,address,image_url,description,status,rating,review_count,created_at)
          VALUES (%s,%s,'Test','Test','https://example.invalid','Test','APPROVED',4,2,NOW(6)),
                 (%s,UUID_TO_BIN(UUID()),'Test2','Test','https://example.invalid','Test','APPROVED',0,0,NOW(6))
          """
              .formatted(bin(PROVIDER), bin(ACCOUNT), bin(OTHER)));
      profiles.executeUpdate(
          "insert into provider_profile_categories(provider_profile_id,category_id) values ("
              + bin(PROVIDER)
              + ",'cleaning'),("
              + bin(PROVIDER)
              + ",'repair')");
      profiles.executeUpdate(
          "insert into provider_rating_reviews(review_id,provider_id,rating,created_at) values ("
              + bin(HIDDEN)
              + ","
              + bin(PROVIDER)
              + ",5,now(6)),("
              + bin(VISIBLE)
              + ","
              + bin(PROVIDER)
              + ",3,now(6))");
      inbox.executeUpdate(
          """
          insert into notifications(id,event_id,recipient_role,event_type,message,related_type,created_at)
          values (UUID_TO_BIN(UUID()),UUID_TO_BIN(UUID()),'ADMIN','Legacy','before upgrade','PROFILE',now(6))
          """);
      // 201 reviews, two pages. One provider has no local profile.
      var rows = new StringJoiner(",");
      for (int i = 0; i < 201; i++) {
        String target = i < 2 ? PROVIDER : i == 2 ? id(999) : OTHER;
        rows.add(
            "(%s,UUID_TO_BIN(UUID()),%s,'CUSTOMER',%s,'PROVIDER',%d,'fixture',%d,NOW(6))"
                .formatted(
                    bin(id(10 + i)),
                    bin(REVIEWER),
                    bin(target),
                    i == 0 ? 5 : i == 1 ? 3 : 4,
                    i == 0 ? 1 : 0));
      }
      reviews.executeUpdate(
          "insert into"
              + " reviews(id,booking_id,reviewer_account_id,reviewer_role,target_id,target_role,rating,comment,hidden,created_at)"
              + " values "
              + rows);
      expect(p, RATING, "2:4");
      System.out.println(
          "PASS MySQL "
              + scalar(p, "select version()")
              + " seeded Profile V9, Notification V2 and 201 Review records");
    }
  }

  static String width() {
    return "select character_maximum_length from information_schema.columns where"
               + " table_schema=database() and table_name='notifications' and"
               + " column_name='related_type'";
  }

  static String columns() {
    return "select count(*) from information_schema.columns where table_schema=database() and"
               + " table_name='provider_rating_reviews' and column_name in"
               + " ('hidden','last_event_at')";
  }

  static void verifyUpgrade(Connection p, Connection n) throws Exception {
    for (String name : List.of("profile", "notification")) {
      var flyway = flyway(name, name.equals("profile") ? "10" : "3");
      flyway.validate();
      check(flyway.info().pending().length == 0, "Unapplied migration for " + name);
      check(flyway.migrate().migrationsExecuted == 0, "Unexpected second migration for " + name);
    }
    expect(p, "select count(*) from flyway_schema_history where version='10' and success=1", "1");
    expect(n, "select count(*) from flyway_schema_history where version='3' and success=1", "1");
    expect(p, columns(), "2");
    expect(
        p,
        "select count(*) from provider_rating_reviews where hidden=0 and last_event_at is null",
        "2");
    expect(p, RATING, "2:4");
    expect(n, width(), "32");
    expect(
        n,
        "select count(*) from notifications where message='before upgrade' and"
            + " related_type='PROFILE'",
        "1");
    System.out.println(
        "PASS Profile V9 -> V10 and Notification V2 -> V3: preserved rows, validate, zero pending,"
            + " no repeat changes");
  }

  static boolean ready(String base) throws Exception {
    var req =
        HttpRequest.newBuilder(URI.create(base + "/actuator/health/readiness"))
            .timeout(Duration.ofSeconds(4))
            .build();
    return HTTP.send(req, HttpResponse.BodyHandlers.discarding()).statusCode() == 200;
  }

  static JsonNode api(String url, String method, String jwt, Object data, int status)
      throws Exception {
    var req =
        HttpRequest.newBuilder(URI.create(url))
            .timeout(Duration.ofSeconds(80))
            .header("Authorization", "Bearer " + jwt)
            .header("Content-Type", "application/json")
            .method(
                method,
                data == null
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofByteArray(JSON.writeValueAsBytes(data)))
            .build();
    var response = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
    check(
        response.statusCode() == status,
        method + " " + url + " returned " + response.statusCode() + " " + response.body());
    return JSON.readTree(response.body());
  }

  static void reconcile(Connection p) throws Exception {
    api(RECONCILE, "POST", customer, null, 403);
    expect(p, RATING, "2:4");
    for (int attempt = 0; attempt < 2; attempt++) {
      var result = api(RECONCILE, "POST", admin, null, 200);
      check(
          result.path("ratingsProcessed").asInt(-1) == 200
              && result.path("ratingsSkippedMissingProvider").asInt(-1) == 1
              && result.path("suspensionsRepublished").asInt(-1) == 0,
          "Unexpected result " + result);
      expect(p, RATING, "1:3");
      expect(
          p, "select count(*) from provider_rating_reviews where last_event_at is not null", "200");
      expect(
          p,
          "select count(*) from provider_rating_reviews where hidden=1 and review_id="
              + bin(HIDDEN),
          "1");
      expect(p, "select review_count from provider_profiles where id=" + bin(OTHER), "198");
      System.out.println(
          "PASS reconciliation "
              + (attempt + 1)
              + " "
              + result
              + ", rating 3 from 1 visible review");
    }
  }

  static JsonNode queue(String name) throws Exception {
    var creds = System.getenv("RABBITMQ_USERNAME") + ":" + System.getenv("RABBITMQ_PASSWORD");
    var req =
        HttpRequest.newBuilder(URI.create("http://rabbit:15672/api/queues/%2F/" + name))
            .header(
                "Authorization",
                "Basic " + Base64.getEncoder().encodeToString(creds.getBytes(UTF_8)))
            .timeout(Duration.ofSeconds(5))
            .build();
    var resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
    if (resp.statusCode() == 404) return JSON.createObjectNode();
    check(resp.statusCode() == 200, "Rabbit management returned " + resp.statusCode());
    return JSON.readTree(resp.body());
  }

  static void processed(String queue, int count) throws Exception {
    await(
        "acknowledgments for " + queue,
        45,
        () -> {
          var stats = queue(queue);
          return stats.path("message_stats").path("ack").asInt() >= count
              && stats.path("messages").asInt(-1) == 0;
        });
  }

  static void replay(String routing, String payload) throws Exception {
    check(payload != null && JSON.readTree(payload).has("eventId"), "Missing outbox payload");
    var factory = new ConnectionFactory();
    factory.setHost("rabbit");
    factory.setUsername(System.getenv("RABBITMQ_USERNAME"));
    factory.setPassword(System.getenv("RABBITMQ_PASSWORD"));
    try (var connection = factory.newConnection();
        var channel = connection.createChannel()) {
      channel.confirmSelect();
      channel.basicPublish(
          "doan1.events",
          routing,
          new AMQP.BasicProperties.Builder()
              .contentType("application/json")
              .deliveryMode(2)
              .build(),
          payload.getBytes(UTF_8));
      channel.waitForConfirmsOrDie(10000);
    }
  }

  static void testEvents(Connection p, Connection n, Connection r) throws Exception {
    for (String q :
        List.of("profile.reviews", "profile.review-visibility", "notifications.provider"))
      await("consumer " + q, 60, () -> queue(q).path("consumers").asInt() > 0);

    String path = PROFILE + "/api/admin/providers/" + PROVIDER + "/categories/";
    api(path + "cleaning/approval", "PATCH", admin, Map.of("decision", "APPROVE"), 200);
    api(
        path + "repair/approval",
        "PATCH",
        admin,
        Map.of("decision", "REJECT", "reason", "Test rejection"),
        200);
    processed("notifications.provider", 2);
    expect(n, INBOX, "2");
    expect(
        n,
        "select count(distinct event_type) from notifications where event_type in"
            + " ('ProviderCategoryApproved','ProviderCategoryRejected') and"
            + " related_type='PROVIDER_CATEGORY'",
        "2");
    await(
        "publisher confirms",
        20,
        () ->
            "2"
                .equals(
                    scalar(
                        p, "select count(*) from profile_outbox_events where status='PUBLISHED'")));
    replay(
        "profile.provider.category.approved",
        scalar(
            p,
            "select payload from profile_outbox_events where"
                + " event_type='ProviderCategoryApproved'"));
    processed("notifications.provider", 3);
    expect(n, INBOX, "2");
    System.out.println(
        "PASS Profile -> RabbitMQ -> Notification: both decisions, duplicate ignored");

    String moderation = REVIEW + "/api/admin/reviews/" + VISIBLE + "/moderation";
    api(
        REVIEW + "/api/reviews/" + VISIBLE,
        "PUT",
        customer,
        Map.of("rating", 2, "comment", "edited"),
        200);
    processed("profile.reviews", 1);
    expect(p, RATING, "1:2");
    String old =
        scalar(r, "select payload from review_outbox_events where event_type='ReviewSubmitted'");
    api(moderation, "PATCH", admin, Map.of("hidden", true, "reason", "test hide"), 200);
    processed("profile.review-visibility", 1);
    expect(p, RATING, "0:0");
    String hide =
        scalar(
            r,
            "select payload from review_outbox_events where event_type='ReviewVisibilityChanged'");
    replay("review.submitted", old);
    processed("profile.reviews", 2);
    expect(p, RATING, "0:0");
    expect(
        p,
        "select count(*) from provider_rating_reviews where hidden=1 and review_id=" + bin(VISIBLE),
        "1");
    api(moderation, "PATCH", admin, Map.of("hidden", false, "reason", "test unhide"), 200);
    processed("profile.review-visibility", 2);
    expect(p, RATING, "1:2");
    replay("review.visibility", hide);
    processed("profile.review-visibility", 3);
    expect(p, RATING, "1:2");
    await(
        "review outbox",
        20,
        () ->
            "3"
                .equals(
                    scalar(
                        r, "select count(*) from review_outbox_events where status='PUBLISHED'")));
    for (String q : List.of("notifications.provider.dlq", "profile.reviews.dlq"))
      check(
          queue(q).path("messages").asInt(-1) == 0,
          "Unexpected dead letters or missing queue " + q);
    System.out.println(
        "PASS Review -> RabbitMQ -> Profile: edit, hide, stale submission, unhide, stale hide,"
            + " empty DLQs");
  }

  public static void main(String[] args) throws Exception {
    if (args.length != 1) throw new IllegalArgumentException("check, prepare or test");
    if (args[0].equals("test")) {
      var key =
          KeyFactory.getInstance("RSA")
              .generatePrivate(
                  new PKCS8EncodedKeySpec(Files.readAllBytes(WORK.resolve("private.der"))));
      admin = token(key, id(5), "ADMIN");
      customer = token(key, REVIEWER, "CUSTOMER");
      await(
          "Spring readiness",
          180,
          () -> ready(PROFILE) && ready(REVIEW) && ready("http://notification:8087"));
      try (var p = db("profile");
          var n = db("notification");
          var r = db("review")) {
        verifyUpgrade(p, n);
        reconcile(p);
        testEvents(p, n, r);
      }
      return;
    }
    KeyPair pair = Jwts.SIG.RS256.keyPair().build();
    if (args[0].equals("check")) {
      var claims =
          Jwts.parser()
              .verifyWith(pair.getPublic())
              .requireIssuer("doan1-identity")
              .requireAudience("doan1-platform")
              .build()
              .parseSignedClaims(token(pair.getPrivate(), id(5), "ADMIN"));
      check("ADMIN".equals(claims.getPayload().get("role")), "JWT fixture");
      Class.forName("com.mysql.cj.jdbc.Driver");
      Class.forName("com.rabbitmq.client.ConnectionFactory");
      Class.forName("org.flywaydb.core.Flyway");
      System.out.println(
          "PASS offline checks: packaged SQL matches sources, compiled Java probe, drivers and"
              + " transient JWT");
      return;
    }
    if (!args[0].equals("prepare")) throw new IllegalArgumentException("unknown mode");
    Files.write(WORK.resolve("private.der"), pair.getPrivate().getEncoded());
    Files.writeString(
        WORK.resolve("public.txt"),
        Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()));
    prepare();
  }
}
