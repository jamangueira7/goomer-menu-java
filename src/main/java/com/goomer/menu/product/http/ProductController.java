package com.goomer.menu.product.http;

import static com.goomer.menu.shared.http.HttpKit.REQUIRED;

import com.goomer.menu.auth.application.AuthPorts.AuthContext;
import com.goomer.menu.product.application.ChangeProductVisibilityUseCase;
import com.goomer.menu.product.application.CreateProductUseCase;
import com.goomer.menu.product.application.DeleteProductUseCase;
import com.goomer.menu.product.application.GetProductUseCase;
import com.goomer.menu.product.application.ListProductsUseCase;
import com.goomer.menu.product.application.ProductDtos.ListProductsQuery;
import com.goomer.menu.product.application.ProductDtos.ProductData;
import com.goomer.menu.product.application.ProductDtos.ProductOutput;
import com.goomer.menu.product.application.ProductDtos.ProductPage;
import com.goomer.menu.product.application.ReorderProductsUseCase;
import com.goomer.menu.product.application.UpdateProductUseCase;
import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.Pagination;
import com.goomer.menu.shared.http.HttpKit;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/products")
@Tag(name = "Produtos")
@SecurityRequirement(name = "bearerAuth")
public class ProductController {
  private final ListProductsUseCase list;
  private final CreateProductUseCase create;
  private final GetProductUseCase get;
  private final UpdateProductUseCase update;
  private final ChangeProductVisibilityUseCase visibility;
  private final ReorderProductsUseCase reorder;
  private final DeleteProductUseCase delete;

  public ProductController(
      ListProductsUseCase list,
      CreateProductUseCase create,
      GetProductUseCase get,
      UpdateProductUseCase update,
      ChangeProductVisibilityUseCase visibility,
      ReorderProductsUseCase reorder,
      DeleteProductUseCase delete) {
    this.list = list;
    this.create = create;
    this.get = get;
    this.update = update;
    this.visibility = visibility;
    this.reorder = reorder;
    this.delete = delete;
  }

  /** A categoria é só texto aqui: a regra (e a mensagem do 422) é do domínio. */
  public record ProductBody(
      @NotNull(message = REQUIRED) @Schema(example = "Chopp 300 ml") String name,
      @NotNull(message = REQUIRED) @Schema(description = "Preço em centavos", example = "1400")
          Integer price,
      @NotNull(message = REQUIRED)
          @Schema(description = "entradas, pratos_principais, sobremesas ou bebidas")
          String category,
      @Schema(description = "Padrão: true") Boolean visible,
      @Schema(description = "Sem janelas, está sempre disponível")
          List<@NotNull(message = REQUIRED) @Valid WindowBody> availability) {

    ProductData toData() {
      return new ProductData(
          name, price, category, visible == null || visible, WindowBody.toData(availability));
    }
  }

  public record VisibilityBody(@NotNull(message = REQUIRED) Boolean visible) {}

  public record OrderBody(
      @NotNull(message = REQUIRED) @Schema(description = "Ids na nova ordem do cardápio")
          List<@NotNull(message = REQUIRED) Long> ids) {}

  public record ProductList(List<ProductOutput> data, Pagination.Meta meta) {}

  @GetMapping
  @Operation(summary = "Lista com filtros category e visible e paginação")
  public ProductList list(
      AuthContext auth,
      @RequestParam(required = false) String category,
      @RequestParam(required = false) String visible,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String perPage) {
    ProductPage result =
        list.execute(
            auth.restaurantId(),
            new ListProductsQuery(
                HttpKit.queryText(category),
                HttpKit.queryBoolean("visible", visible),
                HttpKit.queryInt("page", page),
                HttpKit.queryInt("perPage", perPage)));
    return new ProductList(
        result.items(), new Pagination.Meta(result.page(), result.perPage(), result.total()));
  }

  @PostMapping
  @Operation(summary = "Cria produto (201 com Location)")
  public ResponseEntity<ProductOutput> create(Actor actor, @Valid @RequestBody ProductBody body) {
    ProductOutput output = create.execute(actor, body.toData());
    return ResponseEntity.created(URI.create("/api/v1/products/" + output.id())).body(output);
  }

  @PutMapping("/order")
  @Operation(summary = "Define a ordem dos produtos no cardápio")
  public ResponseEntity<Void> reorder(Actor actor, @Valid @RequestBody OrderBody body) {
    reorder.execute(actor, body.ids());
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/{id}")
  @Operation(summary = "Detalha um produto")
  public ProductOutput get(AuthContext auth, @PathVariable String id) {
    return get.execute(auth.restaurantId(), HttpKit.routeId(id));
  }

  @PutMapping("/{id}")
  @Operation(summary = "Atualiza o produto inteiro")
  public ProductOutput update(
      Actor actor, @PathVariable String id, @Valid @RequestBody ProductBody body) {
    return update.execute(actor, HttpKit.routeId(id), body.toData());
  }

  @PatchMapping("/{id}/visibility")
  @Operation(summary = "Mostra ou esconde no cardápio")
  public ProductOutput visibility(
      Actor actor, @PathVariable String id, @Valid @RequestBody VisibilityBody body) {
    return visibility.execute(actor, HttpKit.routeId(id), body.visible());
  }

  @DeleteMapping("/{id}")
  @Operation(summary = "Exclui o produto e as promoções dele")
  public ResponseEntity<Void> delete(Actor actor, @PathVariable String id) {
    delete.execute(actor, HttpKit.routeId(id));
    return ResponseEntity.noContent().build();
  }
}
