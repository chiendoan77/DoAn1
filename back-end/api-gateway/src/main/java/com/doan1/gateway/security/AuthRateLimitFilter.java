package com.doan1.gateway.security;

import java.net.InetSocketAddress;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Giới hạn số request tới {@code /api/auth/**} theo từng client.
 *
 * <p>Client được xác định bằng giá trị <b>cuối cùng</b> của header {@code X-Forwarded-For} (do
 * proxy tin cậy gần Gateway nhất - Next.js BFF - ghi đè), nếu không có thì dùng địa chỉ socket.
 * Gateway chỉ bind loopback/mạng nội bộ nên client bên ngoài không thể tự đặt header này.
 */
@Component
public class AuthRateLimitFilter implements GlobalFilter, Ordered {
  private static final int LIMIT = 10;
  private static final long WINDOW_SECONDS = 60;
  private static final int MAX_CLIENT_KEY_LENGTH = 64;
  private static final String FORWARDED_FOR = "X-Forwarded-For";

  private final Map<String, Deque<Long>> requests = new ConcurrentHashMap<>();
  private final LongSupplier epochSeconds;
  private final AtomicLong lastSweep;

  @Autowired
  public AuthRateLimitFilter(Clock clock) {
    this(() -> clock.instant().getEpochSecond());
  }

  AuthRateLimitFilter(LongSupplier epochSeconds) {
    this.epochSeconds = epochSeconds;
    this.lastSweep = new AtomicLong(epochSeconds.getAsLong());
  }

  @Override
  public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
    String path = exchange.getRequest().getURI().getPath();
    if (!path.startsWith("/api/auth/")) return chain.filter(exchange);

    long now = epochSeconds.getAsLong();
    sweepExpiredKeys(now);

    String key = clientKey(exchange) + ":" + path;
    Deque<Long> timestamps = requests.computeIfAbsent(key, ignored -> new ArrayDeque<>());
    synchronized (timestamps) {
      while (!timestamps.isEmpty() && now - timestamps.peekFirst() >= WINDOW_SECONDS) {
        timestamps.pollFirst();
      }
      if (timestamps.size() >= LIMIT) {
        exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        exchange.getResponse().getHeaders().set("Retry-After", String.valueOf(WINDOW_SECONDS));
        return exchange.getResponse().setComplete();
      }
      timestamps.addLast(now);
    }
    return chain.filter(exchange);
  }

  /** Số key đang được theo dõi (dùng cho test để kiểm tra việc dọn bộ nhớ). */
  int trackedKeys() {
    return requests.size();
  }

  private static String clientKey(ServerWebExchange exchange) {
    String forwarded = lastForwardedFor(exchange);
    if (forwarded != null) return forwarded;
    InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
    if (remote == null || remote.getAddress() == null) return "unknown";
    return remote.getAddress().getHostAddress();
  }

  private static String lastForwardedFor(ServerWebExchange exchange) {
    var values = exchange.getRequest().getHeaders().get(FORWARDED_FOR);
    if (values == null) return null;
    String last = null;
    for (String value : values) {
      for (String part : value.split(",")) {
        String candidate = part.trim();
        if (!candidate.isEmpty()) last = candidate;
      }
    }
    if (last == null) return null;
    return last.length() > MAX_CLIENT_KEY_LENGTH ? last.substring(0, MAX_CLIENT_KEY_LENGTH) : last;
  }

  /** Xóa các key đã hết cửa sổ để map không phình mãi; chỉ chạy tối đa 1 lần mỗi cửa sổ. */
  private void sweepExpiredKeys(long now) {
    long previous = lastSweep.get();
    if (now - previous < WINDOW_SECONDS || !lastSweep.compareAndSet(previous, now)) return;
    requests
        .entrySet()
        .removeIf(
            entry -> {
              Deque<Long> timestamps = entry.getValue();
              synchronized (timestamps) {
                while (!timestamps.isEmpty() && now - timestamps.peekFirst() >= WINDOW_SECONDS) {
                  timestamps.pollFirst();
                }
                return timestamps.isEmpty();
              }
            });
  }

  @Override
  public int getOrder() {
    return Ordered.HIGHEST_PRECEDENCE + 1;
  }
}
