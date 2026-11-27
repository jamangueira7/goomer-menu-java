package com.goomer.menu.user.http;

import static com.goomer.menu.shared.http.HttpKit.REQUIRED;

import com.goomer.menu.auth.application.AuthPorts.AuthContext;
import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.http.HttpKit;
import com.goomer.menu.shared.http.HttpKit.Data;
import com.goomer.menu.user.application.CreateUserUseCase;
import com.goomer.menu.user.application.CreateUserUseCase.NewUser;
import com.goomer.menu.user.application.DeleteUserUseCase;
import com.goomer.menu.user.application.ListUsersUseCase;
import com.goomer.menu.user.application.UserOutput;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Usuários")
@SecurityRequirement(name = "bearerAuth")
public class UserController {
  private final ListUsersUseCase list;
  private final CreateUserUseCase create;
  private final DeleteUserUseCase delete;

  public UserController(ListUsersUseCase list, CreateUserUseCase create, DeleteUserUseCase delete) {
    this.list = list;
    this.create = create;
    this.delete = delete;
  }

  public record UserBody(
      @NotNull(message = REQUIRED) @Schema(example = "Ana") String name,
      @NotNull(message = REQUIRED) @Schema(example = "ana@bardojoao.com") String email,
      @NotNull(message = REQUIRED) @Schema(description = "Pelo menos 8 caracteres")
          String password) {}

  @GetMapping
  @Operation(summary = "Lista os usuários do restaurante")
  public Data<UserOutput> list(AuthContext auth) {
    return new Data<>(list.execute(auth.restaurantId()));
  }

  @PostMapping
  @Operation(summary = "Cadastra usuário (409 se o e-mail já existe)")
  public ResponseEntity<UserOutput> create(Actor actor, @Valid @RequestBody UserBody body) {
    UserOutput output =
        create.execute(
            actor.restaurantId(), new NewUser(body.name(), body.email(), body.password()), actor);
    return ResponseEntity.created(URI.create("/api/v1/users/" + output.id())).body(output);
  }

  @DeleteMapping("/{id}")
  @Operation(summary = "Remove um usuário (422 para si mesmo)")
  public ResponseEntity<Void> delete(Actor actor, @PathVariable String id) {
    delete.execute(actor, HttpKit.routeId(id));
    return ResponseEntity.noContent().build();
  }
}
