---
name: goomer-java
description: Convenções da Goomer Menu API em Java (Spring Boot 4, JdbcClient, Flyway, arquitetura limpa por módulo). Use ao criar ou mudar caso de uso, entidade, repositório, rota, migration ou teste neste repositório.
---

# Convenções da Goomer Menu API (Java)

## Onde cada coisa mora

```
com.goomer.menu.<módulo>.domain          entidades, objetos de valor (record/enum), erros e interfaces de repositório
com.goomer.menu.<módulo>.application     um caso de uso por ação (XxxUseCase.execute), DTOs (record) e portas
com.goomer.menu.<módulo>.infrastructure  JdbcClient, Nimbus (JWT), Argon2PasswordEncoder, JavaMailSender
com.goomer.menu.<módulo>.http            controllers finos, corpos com Bean Validation, OpenAPI (springdoc)
com.goomer.menu.shared.*                 Money, Weekday, TimeOfDay, TimeWindow, Timezone, Clock, Auditor, Problem Details
com.goomer.menu.bootstrap                ApplicationConfig (único ponto de composição), WebConfig, Commands (seed)
src/main/resources/db/migration          migrations Flyway em SQL escrito à mão (V<n>__nome.sql)
```

Módulos: `product`, `promotion`, `menu`, `auth`, `user`, `audit`, mais `shared`.

## Receitas

- **Nova regra de negócio**: entra na entidade ou no objeto de valor, lançando `ValidationException` (422, com o
  campo), `NotFoundException` (404) ou `ConflictException` (409). Teste em `src/test/java/.../unit`, só com `new`.
- **Novo caso de uso**: classe `final` em `application`, sem anotação, com `execute(...)`; recebe primitivos ou um
  `record` e devolve `record`. Ligue em `bootstrap/ApplicationConfig.java` com `new`. Teste em `.../usecase` com os
  dublês de `support/InMemory.java` e o `FixedClock`.
- **Nova consulta**: SQL à mão no repositório `Jdbc*` (`jdbc.sql(...).params(...)`), `CAST(? AS tipo)` em vez de
  `::`, nomes (`:ids`) só para listas. Escrita com várias instruções vai dentro de `transactions.run`. Teste em
  `.../integration` com `TestDatabase.reset()` (Postgres do Testcontainers).
- **Nova rota**: método no controller do módulo, corpo `record` com `@NotNull(message = HttpKit.REQUIRED)`, id com
  `HttpKit.routeId`, query com `HttpKit.queryInt/queryBoolean`, contexto com parâmetro `AuthContext` ou `Actor`. Rota
  nova protegida precisa estar no `securityMatcher` de `WebConfig`. Teste em `.../e2e` herdando `ApiTestBase`.
- **Mudança de esquema**: novo `V<n>__nome.sql`; regras que dá para garantir no banco (CHECK, EXCLUDE, FK) entram lá
  também. Nunca edite uma migration já aplicada.
- **Nova escrita**: o caso de uso recebe um `Actor` e embrulha a escrita em `auditor.run(actor, () -> ...)`,
  devolvendo `Audit.audited(resultado, ação, tipo, id, changes)`.

## Checklist antes do commit

1. `./mvnw -B test` limpo (Spotless, Checkstyle, ArchUnit, unitário e caso de uso).
2. `./mvnw -B verify` com integração, ponta a ponta e cobertura (domain e application >= 90%).
3. Commit `tipo(escopo): descrição` (<= 200 caracteres), <= 6 arquivos e 600 linhas, na branch `feature/<nome>`.
