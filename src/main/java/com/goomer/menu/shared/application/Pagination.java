package com.goomer.menu.shared.application;

import com.goomer.menu.shared.domain.ValidationException;

/** Página pedida, com padrões e limites; a mesma regra em produtos e no log de auditoria. */
public record Pagination(int page, int perPage) {
  public static final int MAX_PER_PAGE = 100;

  public static Pagination of(Integer page, Integer perPage, int defaultPerPage) {
    int resolvedPage = page == null ? 1 : page;
    int resolvedPerPage = perPage == null ? defaultPerPage : perPage;
    if (resolvedPage < 1 || resolvedPerPage < 1 || resolvedPerPage > MAX_PER_PAGE) {
      throw new ValidationException("page precisa ser >= 1 e perPage entre 1 e 100.", "page");
    }
    return new Pagination(resolvedPage, resolvedPerPage);
  }

  public long offset() {
    return (long) (page - 1) * perPage;
  }

  /** Metadados de página como saem na resposta ({@code meta}). */
  public record Meta(int page, int perPage, long total) {}

  public Meta meta(long total) {
    return new Meta(page, perPage, total);
  }
}
