package com.goomer.menu.user.infrastructure;

import com.goomer.menu.shared.infrastructure.Sql;
import com.goomer.menu.user.domain.Email;
import com.goomer.menu.user.domain.User;
import com.goomer.menu.user.domain.UserErrors.EmailAlreadyTakenException;
import com.goomer.menu.user.domain.UserRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcUserRepository implements UserRepository {
  private static final String SELECT =
      "SELECT id, restaurant_id, name, email, password_hash FROM users ";

  private final JdbcClient jdbc;

  public JdbcUserRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  private static User map(ResultSet row, int rowNum) throws SQLException {
    return User.restore(
        row.getLong("id"),
        row.getLong("restaurant_id"),
        row.getString("name"),
        Email.fromString(row.getString("email")),
        row.getString("password_hash"));
  }

  @Override
  public long nextId() {
    return jdbc.sql("SELECT nextval(pg_get_serial_sequence('users', 'id'))")
        .query(Long.class)
        .single();
  }

  @Override
  public void save(User user) {
    try {
      jdbc.sql(
              """
              INSERT INTO users (id, restaurant_id, name, email, password_hash)
              VALUES (?, ?, ?, ?, ?)
              ON CONFLICT (id) DO UPDATE SET
                name = EXCLUDED.name,
                email = EXCLUDED.email,
                password_hash = EXCLUDED.password_hash,
                updated_at = now()
              """)
          .params(
              user.id(),
              user.restaurantId(),
              user.name(),
              user.email().value(),
              user.passwordHash())
          .update();
    } catch (DataAccessException error) {
      if (Sql.UNIQUE_VIOLATION.equals(Sql.stateOf(error))) {
        throw new EmailAlreadyTakenException(user.email());
      }
      throw error;
    }
  }

  @Override
  public Optional<User> findByEmail(Email email) {
    return jdbc.sql(SELECT + "WHERE email = ?")
        .param(email.value())
        .query(JdbcUserRepository::map)
        .optional();
  }

  @Override
  public Optional<User> findById(long id) {
    return jdbc.sql(SELECT + "WHERE id = ?").param(id).query(JdbcUserRepository::map).optional();
  }

  @Override
  public Optional<User> find(long restaurantId, long id) {
    return jdbc.sql(SELECT + "WHERE id = ? AND restaurant_id = ?")
        .params(id, restaurantId)
        .query(JdbcUserRepository::map)
        .optional();
  }

  @Override
  public List<User> ofRestaurant(long restaurantId) {
    return jdbc.sql(SELECT + "WHERE restaurant_id = ? ORDER BY id")
        .param(restaurantId)
        .query(JdbcUserRepository::map)
        .list();
  }

  @Override
  public void delete(long id) {
    jdbc.sql("DELETE FROM users WHERE id = ?").param(id).update();
  }
}
