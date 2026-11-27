package com.goomer.menu.user.domain;

import com.goomer.menu.shared.domain.ConflictException;
import com.goomer.menu.shared.domain.NotFoundException;
import com.goomer.menu.shared.domain.ValidationException;

/** Erros de domínio dos usuários, com as mensagens que a API devolve. */
public final class UserErrors {
  private UserErrors() {}

  public static class UserNotFoundException extends NotFoundException {
    private static final long serialVersionUID = 1L;

    public UserNotFoundException(long id) {
      super("Usuário " + id + " não encontrado.");
    }
  }

  public static class EmailAlreadyTakenException extends ConflictException {
    private static final long serialVersionUID = 1L;

    public EmailAlreadyTakenException(Email email) {
      super("Já existe um usuário com o e-mail " + email.value() + ".");
    }
  }

  public static class CannotDeleteSelfException extends ValidationException {
    private static final long serialVersionUID = 1L;

    public CannotDeleteSelfException() {
      super("Você não pode remover a si mesmo.", "id");
    }
  }
}
