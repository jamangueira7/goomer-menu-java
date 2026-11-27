package com.goomer.menu.user.application;

import com.goomer.menu.user.domain.Password;

/** Porta de hash de senha (Argon2id na infraestrutura). */
public interface PasswordHasher {
  String hash(Password password);

  /** Hash corrompido ou de outro formato conta como senha errada. */
  boolean verify(String plain, String hash);
}
