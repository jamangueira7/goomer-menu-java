package com.goomer.menu.promotion.http;

import static com.goomer.menu.shared.http.HttpKit.REQUIRED;

import com.goomer.menu.auth.application.AuthPorts.AuthContext;
import com.goomer.menu.promotion.application.CreatePromotionUseCase;
import com.goomer.menu.promotion.application.DeletePromotionUseCase;
import com.goomer.menu.promotion.application.GetPromotionUseCase;
import com.goomer.menu.promotion.application.ListPromotionsUseCase;
import com.goomer.menu.promotion.application.PromotionDtos.PromotionData;
import com.goomer.menu.promotion.application.PromotionDtos.PromotionOutput;
import com.goomer.menu.promotion.application.UpdatePromotionUseCase;
import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.http.HttpKit;
import com.goomer.menu.shared.http.HttpKit.Data;
import com.goomer.menu.shared.http.HttpKit.WindowBody;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/promotions")
@Tag(name = "Promoções")
@SecurityRequirement(name = "bearerAuth")
public class PromotionController {
  private final ListPromotionsUseCase list;
  private final CreatePromotionUseCase create;
  private final GetPromotionUseCase get;
  private final UpdatePromotionUseCase update;
  private final DeletePromotionUseCase delete;

  public PromotionController(
      ListPromotionsUseCase list,
      CreatePromotionUseCase create,
      GetPromotionUseCase get,
      UpdatePromotionUseCase update,
      DeletePromotionUseCase delete) {
    this.list = list;
    this.create = create;
    this.get = get;
    this.update = update;
    this.delete = delete;
  }

  public record PromotionBody(
      @NotNull(message = REQUIRED) @Schema(example = "Happy hour: chopp pela metade do preço")
          String description,
      @NotNull(message = REQUIRED)
          @Schema(
              description = "Preço promocional em centavos, menor que o normal",
              example = "700")
          Integer price,
      @NotNull(message = REQUIRED) @Schema(description = "Dias e horários em que a promoção vale")
          List<@NotNull(message = REQUIRED) @Valid WindowBody> windows) {

    PromotionData toData() {
      return new PromotionData(description, price, WindowBody.toData(windows));
    }
  }

  public record CreatePromotionBody(
      @NotNull(message = REQUIRED) @Schema(example = "1") Long productId,
      @NotNull(message = REQUIRED) @Schema(example = "Happy hour: chopp pela metade do preço")
          String description,
      @NotNull(message = REQUIRED)
          @Schema(
              description = "Preço promocional em centavos, menor que o normal",
              example = "700")
          Integer price,
      @NotNull(message = REQUIRED) @Schema(description = "Dias e horários em que a promoção vale")
          List<@NotNull(message = REQUIRED) @Valid WindowBody> windows) {

    PromotionData toData() {
      return new PromotionData(description, price, WindowBody.toData(windows));
    }
  }

  @GetMapping
  @Operation(summary = "Lista promoções, com filtro productId")
  public Data<PromotionOutput> list(
      AuthContext auth, @RequestParam(required = false) String productId) {
    Integer product = HttpKit.queryInt("productId", productId);
    return new Data<>(
        list.execute(auth.restaurantId(), product == null ? null : product.longValue()));
  }

  @PostMapping
  @Operation(summary = "Cria promoção (409 se a janela se sobrepõe)")
  public ResponseEntity<PromotionOutput> create(
      Actor actor, @Valid @RequestBody CreatePromotionBody body) {
    PromotionOutput output = create.execute(actor, body.productId(), body.toData());
    return ResponseEntity.created(URI.create("/api/v1/promotions/" + output.id())).body(output);
  }

  @GetMapping("/{id}")
  @Operation(summary = "Detalha uma promoção")
  public PromotionOutput get(AuthContext auth, @PathVariable String id) {
    return get.execute(auth.restaurantId(), HttpKit.routeId(id));
  }

  @PutMapping("/{id}")
  @Operation(summary = "Atualiza descrição, preço e janelas")
  public PromotionOutput update(
      Actor actor, @PathVariable String id, @Valid @RequestBody PromotionBody body) {
    return update.execute(actor, HttpKit.routeId(id), body.toData());
  }

  @DeleteMapping("/{id}")
  @Operation(summary = "Exclui a promoção")
  public ResponseEntity<Void> delete(Actor actor, @PathVariable String id) {
    delete.execute(actor, HttpKit.routeId(id));
    return ResponseEntity.noContent().build();
  }
}
