package com.goomer.menu.product.application;

import com.goomer.menu.product.domain.ProductRepository;
import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.Audit;
import com.goomer.menu.shared.application.Auditor;
import com.goomer.menu.shared.domain.ValidationException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Recebe os ids na nova ordem do cardápio. Os ids listados ganham as posições 1..n; os que ficaram
 * de fora vão para depois deles, mantendo a ordem relativa que já tinham.
 */
public final class ReorderProductsUseCase {
  private final ProductRepository products;
  private final Auditor auditor;

  public ReorderProductsUseCase(ProductRepository products, Auditor auditor) {
    this.products = products;
    this.auditor = auditor;
  }

  public void execute(Actor actor, List<Long> ids) {
    if (ids.isEmpty()) {
      throw new ValidationException("Informe ao menos um id de produto.", "ids");
    }
    if (new HashSet<>(ids).size() != ids.size()) {
      throw new ValidationException("A lista de ids tem repetições.", "ids");
    }
    auditor.run(
        actor,
        () -> {
          List<Long> existing = products.idsOf(actor.restaurantId());
          List<Long> unknown = ids.stream().filter(id -> !existing.contains(id)).toList();
          if (!unknown.isEmpty()) {
            String list = unknown.stream().map(String::valueOf).collect(Collectors.joining(", "));
            throw new ValidationException("Produtos inexistentes: " + list + ".", "ids");
          }
          List<Long> ordered = new ArrayList<>(ids);
          existing.stream().filter(id -> !ids.contains(id)).forEach(ordered::add);
          Map<Long, Integer> positions = new LinkedHashMap<>();
          for (int i = 0; i < ordered.size(); i++) {
            positions.put(ordered.get(i), i + 1);
          }
          products.savePositions(actor.restaurantId(), positions);
          return Audit.audited(
              null,
              "product.reordered",
              Audit.EntityType.PRODUCT,
              null,
              Audit.onlyAfter(Map.of("ids", List.copyOf(ids))));
        });
  }
}
