package com.goomer.menu.menu.http;

import com.goomer.menu.menu.application.GetMenuUseCase;
import com.goomer.menu.menu.application.GetMenuUseCase.Menu;
import com.goomer.menu.shared.http.HttpKit;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Rota pública: o cardápio não pede token. */
@RestController
@Tag(name = "Cardápio")
public class MenuController {
  private final GetMenuUseCase menu;

  public MenuController(GetMenuUseCase menu) {
    this.menu = menu;
  }

  @GetMapping("/api/v1/restaurants/{id}/menu")
  @Operation(
      summary = "Cardápio consolidado (público)",
      description =
          "Só produtos visíveis e disponíveis agora no fuso do restaurante, agrupados por"
              + " categoria, com a promoção ativa.")
  public Menu menu(@PathVariable String id) {
    return menu.execute(HttpKit.routeId(id));
  }
}
