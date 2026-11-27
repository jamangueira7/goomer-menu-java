# Goomer Menu API (Java)

Trilha 3 do plano em `docs/visao-geral.md` (o contrato comum: regras, rotas, esquema e testes). Java 21 + Spring Boot 4.2
(Web MVC, Security, `JdbcClient`), Flyway nas migrations, arquitetura limpa organizada por módulo. Convenções
detalhadas na skill `.claude/skills/goomer-java/SKILL.md`.

## Ambiente

- Sem Java no host (o Java do WSL é o 8): tudo roda em container. `make` pode não estar instalado; use o
  `docker compose` equivalente do `Makefile`.
- Subir: `docker compose up -d --build` (API em `localhost:8092`, Mailpit em `localhost:8028`, Postgres sem porta no host).
- Testes: `docker compose --profile test run --rm test ./mvnw -B verify` (tudo) ou `./mvnw -B test` (só unitário,
  caso de uso e arquitetura). Integração e ponta a ponta sobem o Postgres via Testcontainers (o serviço `test` monta
  o socket do Docker).
- Formatar: `... run --rm test ./mvnw -B spotless:apply`. O Spotless e o Checkstyle rodam no `validate`, antes de compilar.

## Regras que não se negociam

- `domain` não importa nada de fora do domínio (nem application, nem Spring, nem `java.sql`). O ArchUnit barra.
- `application` não conhece infraestrutura, HTTP, Spring nem Jackson. Casos de uso são classes simples, criadas com
  `new` em `bootstrap/ApplicationConfig.java`, o único ponto de composição.
- SQL escrito à mão no `JdbcClient`; nada de JPA/Hibernate. Flyway só para o esquema (`src/main/resources/db/migration`).
- O restaurante das rotas protegidas vem sempre do token (`AuthContext`/`Actor` como parâmetro), nunca da URL.
  Recurso de outro restaurante é 404.
- Erros em Problem Details; preços em centavos (`Money`); hora "agora" sempre via o `Clock` do domínio.
- Toda escrita de negócio passa pelo `Auditor` (escrita + `audit_logs` na mesma transação); nunca grave senha, hash
  ou token no log.
- Cobertura de linhas e ramos >= 90% em cada pacote `domain` e `application` (o JaCoCo falha o `verify` abaixo disso).

## Git

- Uma branch por funcionalidade (`feature/<nome>`), fast-forward na `main`; nunca commit direto na `main`.
- Commits `tipo(escopo): descrição`, até 200 caracteres, sem Co-Authored-By. No máximo 6 arquivos e 600 linhas por commit.
- Hooks em `.githooks` (`git config core.hooksPath .githooks`); o `pre-push` roda Spotless, Checkstyle, ArchUnit e
  os testes unitários.
