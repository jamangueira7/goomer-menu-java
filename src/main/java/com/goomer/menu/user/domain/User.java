package com.goomer.menu.user.domain;

import com.goomer.menu.shared.domain.Text;
import com.goomer.menu.shared.domain.ValidationException;

/** Usuário de um restaurante. A senha só existe como hash. */
public final class User {
  public static final int MAX_NAME_LENGTH = 120;

  private final long id;
  private final long restaurantId;
  private final String name;
  private final Email email;
  private String passwordHash;

  private User(long id, long restaurantId, String name, Email email, String passwordHash) {
    this.id = id;
    this.restaurantId = restaurantId;
    this.name = name;
    this.email = email;
    this.passwordHash = passwordHash;
  }

  public static User register(
      long id, long restaurantId, String name, Email email, String passwordHash) {
    String trimmed = name == null ? "" : name.strip();
    if (trimmed.isEmpty() || Text.length(trimmed) > MAX_NAME_LENGTH) {
      throw new ValidationException("O nome é obrigatório e tem no máximo 120 caracteres.", "name");
    }
    return new User(id, restaurantId, trimmed, email, passwordHash);
  }

  public static User restore(
      long id, long restaurantId, String name, Email email, String passwordHash) {
    return new User(id, restaurantId, name, email, passwordHash);
  }

  public void changePassword(String newPasswordHash) {
    this.passwordHash = newPasswordHash;
  }

  public long id() {
    return id;
  }

  public long restaurantId() {
    return restaurantId;
  }

  public String name() {
    return name;
  }

  public Email email() {
    return email;
  }

  public String passwordHash() {
    return passwordHash;
  }
}
