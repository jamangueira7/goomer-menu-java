package com.goomer.menu.support;

import com.goomer.menu.audit.application.AuditLogReader;
import com.goomer.menu.auth.application.AuthPorts.AccessTokens;
import com.goomer.menu.auth.application.AuthPorts.AuthContext;
import com.goomer.menu.auth.application.AuthPorts.Mailer;
import com.goomer.menu.auth.application.AuthPorts.ResetRequestThrottle;
import com.goomer.menu.auth.domain.PasswordResetToken;
import com.goomer.menu.auth.domain.PasswordResetTokenRepository;
import com.goomer.menu.menu.application.MenuReader;
import com.goomer.menu.menu.domain.Restaurant;
import com.goomer.menu.menu.domain.RestaurantRepository;
import com.goomer.menu.product.domain.Product;
import com.goomer.menu.product.domain.ProductRepository;
import com.goomer.menu.promotion.domain.Promotion;
import com.goomer.menu.promotion.domain.PromotionRepository;
import com.goomer.menu.shared.application.Audit;
import com.goomer.menu.shared.application.AuditLog;
import com.goomer.menu.shared.application.Auditor;
import com.goomer.menu.shared.application.TransactionManager;
import com.goomer.menu.shared.application.UnauthenticatedException;
import com.goomer.menu.shared.domain.Clock;
import com.goomer.menu.shared.domain.LocalMoment;
import com.goomer.menu.user.application.PasswordHasher;
import com.goomer.menu.user.domain.Email;
import com.goomer.menu.user.domain.Password;
import com.goomer.menu.user.domain.User;
import com.goomer.menu.user.domain.UserRepository;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Dublês em memória das portas, com as mesmas regras das implementações de verdade. */
public final class InMemory {
  private InMemory() {}

  /** Cópia da entidade, para o teste não enxergar mudanças feitas fora do save (como um banco). */
  static Product copy(Product product) {
    return Product.restore(product.state());
  }

  static Promotion copy(Promotion p) {
    return Promotion.restore(p.id(), p.productId(), p.description(), p.price(), p.windows());
  }

  static User copy(User u) {
    return User.restore(u.id(), u.restaurantId(), u.name(), u.email(), u.passwordHash());
  }

  public static final class Products implements ProductRepository {
    public final Map<Long, Product> items = new LinkedHashMap<>();
    private long sequence;

    @Override
    public long nextId() {
      return ++sequence;
    }

    @Override
    public void save(Product product) {
      items.put(product.id(), copy(product));
    }

    @Override
    public Optional<Product> find(long restaurantId, long id) {
      return Optional.ofNullable(items.get(id))
          .filter(p -> p.belongsTo(restaurantId))
          .map(InMemory::copy);
    }

    @Override
    public SearchResult search(long restaurantId, Search filter) {
      List<Product> matching =
          ordered(restaurantId).stream()
              .filter(p -> filter.category() == null || p.category() == filter.category())
              .filter(p -> filter.visible() == null || p.visible() == filter.visible())
              .toList();
      int start = (filter.page() - 1) * filter.perPage();
      List<Product> page =
          matching.stream().skip(start).limit(filter.perPage()).map(InMemory::copy).toList();
      return new SearchResult(page, matching.size());
    }

    @Override
    public int lastPosition(long restaurantId) {
      return ordered(restaurantId).stream().mapToInt(Product::position).max().orElse(0);
    }

    @Override
    public List<Long> idsOf(long restaurantId) {
      return ordered(restaurantId).stream().map(Product::id).toList();
    }

    @Override
    public void savePositions(long restaurantId, Map<Long, Integer> positions) {
      positions.forEach(
          (id, position) -> {
            Product product = items.get(id);
            if (product != null && product.belongsTo(restaurantId)) {
              product.moveTo(position);
            }
          });
    }

    @Override
    public void delete(long restaurantId, long id) {
      if (items.containsKey(id) && items.get(id).belongsTo(restaurantId)) {
        items.remove(id);
      }
    }

    public List<Product> ordered(long restaurantId) {
      return items.values().stream()
          .filter(p -> p.belongsTo(restaurantId))
          .sorted(Comparator.comparingInt(Product::position).thenComparingLong(Product::id))
          .toList();
    }
  }

  /** Promoções em memória; o "ON DELETE CASCADE" vem de consultar o repositório de produtos. */
  public static final class Promotions implements PromotionRepository {
    public final Map<Long, Promotion> items = new LinkedHashMap<>();
    private final Products products;
    private long sequence;

    public Promotions(Products products) {
      this.products = products;
    }

    @Override
    public long nextId() {
      return ++sequence;
    }

    @Override
    public void save(Promotion promotion) {
      items.put(promotion.id(), copy(promotion));
    }

    @Override
    public Optional<Promotion> find(long restaurantId, long id) {
      return alive().stream()
          .filter(p -> p.id() == id)
          .filter(p -> products.items.get(p.productId()).belongsTo(restaurantId))
          .findFirst()
          .map(InMemory::copy);
    }

    @Override
    public List<Promotion> ofProduct(long productId) {
      return alive().stream().filter(p -> p.productId() == productId).map(InMemory::copy).toList();
    }

    @Override
    public List<Promotion> ofRestaurant(long restaurantId, Long productId) {
      return alive().stream()
          .filter(p -> products.items.get(p.productId()).belongsTo(restaurantId))
          .filter(p -> productId == null || p.productId() == productId)
          .map(InMemory::copy)
          .toList();
    }

    @Override
    public void delete(long id) {
      items.remove(id);
    }

    private List<Promotion> alive() {
      return items.values().stream()
          .filter(p -> products.items.containsKey(p.productId()))
          .sorted(Comparator.comparingLong(Promotion::id))
          .toList();
    }
  }

  /** Leitor de cardápio e repositório de restaurantes em memória, com as regras da consulta SQL. */
  public static final class Menu implements MenuReader, RestaurantRepository {
    private final Map<Long, Restaurant> restaurants = new LinkedHashMap<>();
    private final Products products;
    private final Promotions promotions;

    public Menu(Products products, Promotions promotions) {
      this.products = products;
      this.promotions = promotions;
    }

    public void add(Restaurant restaurant) {
      restaurants.put(restaurant.id(), restaurant);
    }

    @Override
    public Optional<Restaurant> find(long id) {
      return Optional.ofNullable(restaurants.get(id));
    }

    @Override
    public List<Item> itemsAt(long restaurantId, LocalMoment moment) {
      List<Item> items = new ArrayList<>();
      products.ordered(restaurantId).stream()
          .filter(p -> p.visible() && p.isAvailableAt(moment))
          .sorted(
              Comparator.comparingInt((Product p) -> p.category().ordinal())
                  .thenComparingInt(Product::position)
                  .thenComparing(Product::name))
          .forEach(
              product -> {
                ActivePromotion promotion = null;
                for (Promotion candidate : promotions.ofProduct(product.id())) {
                  var window = candidate.activeWindowAt(moment);
                  if (window.isPresent()) {
                    promotion =
                        new ActivePromotion(
                            candidate.description(),
                            candidate.price().cents(),
                            window.get().end().format());
                    break;
                  }
                }
                items.add(
                    new Item(
                        product.id(),
                        product.name(),
                        product.category().value(),
                        product.price().cents(),
                        promotion));
              });
      return items;
    }
  }

  public static final class Users implements UserRepository {
    public final Map<Long, User> items = new LinkedHashMap<>();
    private long sequence;

    @Override
    public long nextId() {
      return ++sequence;
    }

    @Override
    public void save(User user) {
      items.put(user.id(), copy(user));
    }

    @Override
    public Optional<User> findByEmail(Email email) {
      return items.values().stream()
          .filter(u -> u.email().equals(email))
          .findFirst()
          .map(InMemory::copy);
    }

    @Override
    public Optional<User> findById(long id) {
      return Optional.ofNullable(items.get(id)).map(InMemory::copy);
    }

    @Override
    public Optional<User> find(long restaurantId, long id) {
      return findById(id).filter(u -> u.restaurantId() == restaurantId);
    }

    @Override
    public List<User> ofRestaurant(long restaurantId) {
      return items.values().stream()
          .filter(u -> u.restaurantId() == restaurantId)
          .map(InMemory::copy)
          .toList();
    }

    @Override
    public void delete(long id) {
      items.remove(id);
    }
  }

  /** Hash de mentira, determinístico e rápido (o Argon2id de verdade é testado na integração). */
  public static final class FakeHasher implements PasswordHasher {
    @Override
    public String hash(Password password) {
      return "hashed:" + password.plain();
    }

    @Override
    public boolean verify(String plain, String hash) {
      return hash.equals("hashed:" + plain);
    }
  }

  /** Dublês das portas de autenticação, todos em memória e determinísticos. */
  public static final class AuthFakes
      implements AccessTokens, Mailer, ResetRequestThrottle, PasswordResetTokenRepository {
    private static final Pattern TOKEN = Pattern.compile("^token-(\\d+)-(\\d+)-(.+)$");

    public record Sent(String to, String name, String link) {}

    public record Request(String email, String ip, Instant at) {}

    public final List<Sent> sent = new ArrayList<>();
    public final List<Request> requests = new ArrayList<>();
    public final Map<String, PasswordResetToken> tokens = new LinkedHashMap<>();

    @Override
    public String issue(long userId, long restaurantId, String email) {
      return "token-" + userId + "-" + restaurantId + "-" + email;
    }

    @Override
    public AuthContext verify(String token) {
      Matcher match = TOKEN.matcher(token);
      if (!match.matches()) {
        throw new UnauthenticatedException("Token inválido.");
      }
      return new AuthContext(
          Long.parseLong(match.group(1)), Long.parseLong(match.group(2)), match.group(3));
    }

    @Override
    public void sendPasswordReset(String toEmail, String toName, String resetLink) {
      sent.add(new Sent(toEmail, toName, resetLink));
    }

    @Override
    public long countByEmailSince(String email, Instant since) {
      return requests.stream()
          .filter(r -> r.email().equals(email) && r.at().isAfter(since))
          .count();
    }

    @Override
    public long countByIpSince(String ip, Instant since) {
      return requests.stream().filter(r -> r.ip().equals(ip) && r.at().isAfter(since)).count();
    }

    @Override
    public void record(String email, String ip, Instant at) {
      requests.add(new Request(email, ip, at));
    }

    @Override
    public void save(PasswordResetToken token) {
      tokens.put(
          token.tokenHash(),
          PasswordResetToken.restore(
              token.tokenHash(), token.userId(), token.expiresAt(), token.usedAt()));
    }

    @Override
    public Optional<PasswordResetToken> findByHash(String tokenHash) {
      return Optional.ofNullable(tokens.get(tokenHash))
          .map(
              t ->
                  PasswordResetToken.restore(t.tokenHash(), t.userId(), t.expiresAt(), t.usedAt()));
    }

    @Override
    public void invalidateOpenTokensOf(long userId, Instant now) {
      tokens.replaceAll(
          (hash, t) ->
              t.userId() == userId && t.usedAt() == null
                  ? PasswordResetToken.restore(hash, userId, t.expiresAt(), now)
                  : t);
    }

    /** Último token em texto puro enviado por e-mail. */
    public String lastToken() {
      if (sent.isEmpty()) {
        throw new IllegalStateException("Nenhum e-mail com token foi enviado.");
      }
      String query = URI.create(sent.get(sent.size() - 1).link()).getQuery();
      for (String pair : query.split("&")) {
        if (pair.startsWith("token=")) {
          return pair.substring("token=".length());
        }
      }
      throw new IllegalStateException("E-mail sem token.");
    }
  }

  /** Log de auditoria em memória: grava as entradas e responde às consultas do endpoint. */
  public static final class AuditTrail implements AuditLog, AuditLogReader, TransactionManager {
    public record Recorded(Audit.Entry entry, Instant at) {}

    public final List<Recorded> entries = new ArrayList<>();
    private final Clock clock;

    public AuditTrail() {
      this(new FixedClock());
    }

    public AuditTrail(Clock clock) {
      this.clock = clock;
    }

    /** Sem banco não há rollback de verdade; a atomicidade é testada na integração. */
    @Override
    public <T> T run(Supplier<T> work) {
      return work.get();
    }

    @Override
    public void record(Audit.Entry entry) {
      entries.add(new Recorded(entry, clock.now()));
    }

    @Override
    public SearchResult search(Search query) {
      List<StoredEntry> matching = new ArrayList<>();
      for (int i = entries.size() - 1; i >= 0; i--) {
        Recorded recorded = entries.get(i);
        Audit.Entry entry = recorded.entry();
        if (entry.actor().restaurantId() == query.restaurantId()
            && entry.actor().userId() == query.actorUserId()
            && !recorded.at().isBefore(query.from())
            && recorded.at().isBefore(query.until())) {
          matching.add(
              new StoredEntry(
                  i + 1,
                  entry.actor().email(),
                  entry.action(),
                  entry.entityType().value(),
                  entry.entityId(),
                  entry.changes(),
                  entry.actor().ip(),
                  recorded.at()));
        }
      }
      int start = (query.page() - 1) * query.perPage();
      return new SearchResult(
          matching.stream().skip(start).limit(query.perPage()).toList(), matching.size());
    }

    @Override
    public Optional<String> lastActorEmail(long restaurantId, long actorUserId) {
      for (int i = entries.size() - 1; i >= 0; i--) {
        Audit.Entry entry = entries.get(i).entry();
        if (entry.actor().restaurantId() == restaurantId && entry.actor().userId() == actorUserId) {
          return Optional.of(entry.actor().email());
        }
      }
      return Optional.empty();
    }

    /** Auditor que grava neste log, para montar os casos de uso nos testes. */
    public Auditor auditor() {
      return new Auditor(this, this);
    }

    public List<String> actions() {
      return entries.stream().map(r -> r.entry().action()).toList();
    }

    public Audit.Entry last() {
      return entries.get(entries.size() - 1).entry();
    }

    public Audit.Entry get(int index) {
      return entries.get(index).entry();
    }
  }
}
