# Goomer Menu API (Java)

API para um restaurante cadastrar produtos e promoções com dia e hora marcados, e publicar o cardápio do momento.
Se é sexta às 18h30 no fuso do restaurante, o cardápio já sai com o chopp em promoção. Às 20h, a promoção some
sozinha.

É a versão em Java do desafio técnico da Goomer, a trilha 3 do plano: Java 21, Spring Boot 4.2, SQL escrito à mão no
`JdbcClient` e testes em quatro níveis. O plano completo, com as mesmas regras em TypeScript e PHP, está em
[`docs/visao-geral.md`](docs/visao-geral.md). As outras versões estão em
[jamangueira7/goomer-menu-ts](https://github.com/jamangueira7/goomer-menu-ts) e
[jamangueira7/goomer-menu-php](https://github.com/jamangueira7/goomer-menu-php).

**Destaques**

- **Cardápio em uma consulta só:** um `LEFT JOIN LATERAL` monta o cardápio, já no fuso de cada restaurante.
- **Regras garantidas duas vezes:** o domínio valida, e o Postgres garante de novo com `CHECK` e `EXCLUDE USING gist`.
  Nem um `INSERT` feito direto no banco consegue criar duas promoções sobrepostas.
- **Spring Boot sem Spring no domínio:** domínio e casos de uso não têm uma anotação sequer. O ArchUnit falha o build
  se o domínio importar Spring, Jackson, `java.sql` ou até a camada de aplicação.
- **Log de auditoria em toda escrita:** quem fez, o quê, de/para e IP, gravado na mesma transação da escrita e
  consultável por usuário e período.
- **135 testes:** os de integração sobem um Postgres de verdade pelo Testcontainers, e os de ponta a ponta leem o
  e-mail no Mailpit. Cobertura de 99,3% das linhas e 100% dos ramos em domínio e casos de uso, checada pelo JaCoCo a
  cada `mvn verify`.
- **Sobe com um comando:** `docker compose up` cria o banco, roda as migrations do Flyway e o seed e sobe a API com um
  admin de exemplo.

## Sumário

- [Stack](#stack)
- [Rodando em 1 minuto](#rodando-em-1-minuto)
- [Rotas](#rotas)
- [Passo a passo com curl](#passo-a-passo-com-curl)
- [Arquitetura](#arquitetura)
- [Regras de negócio e decisões](#regras-de-negócio-e-decisões)
- [Testes e qualidade](#testes-e-qualidade)
- [Desafios técnicos](#desafios-técnicos)
- [Comparando com as versões PHP e TypeScript](#comparando-com-as-versões-php-e-typescript)

## Stack

| Camada | Escolha | Por quê |
| --- | --- | --- |
| Linguagem | Java 21 (Temurin) | LTS com `record`, `switch` com padrões e text blocks; os objetos de valor viram `record` imutáveis |
| HTTP | Spring Boot 4.2 + Web MVC | Pedido do plano. O framework fica na borda: controllers finos e um `@RestControllerAdvice` |
| Validação | Bean Validation | Só nos corpos das rotas, com as mesmas mensagens do PHP e do TS; a regra de negócio fica no domínio |
| Injeção de dependência | Spring, num lugar só | Os casos de uso nascem com `new` em `bootstrap/ApplicationConfig.java`, o único ponto de composição |
| Banco | Postgres 16 + `JdbcClient` | SQL à mão com `?`, sem JPA nem Hibernate; `btree_gist` para impedir janelas sobrepostas |
| Migrations | Flyway | O padrão do ecossistema; SQL escrito à mão, igual ao das outras trilhas |
| Autenticação | Spring Security + JWT HS256 (Nimbus) + Argon2id | Resource server stateless; token de 1 hora; senha com o hash recomendado hoje |
| E-mail | `spring-boot-starter-mail` + Mailpit | Recuperação de senha testável na máquina local |
| Documentação | springdoc-openapi | OpenAPI gerado dos controllers, servido em `/docs` só no perfil `dev` |
| Testes | JUnit 5 + AssertJ + Testcontainers + ArchUnit | Quatro níveis mais a regra de arquitetura; JaCoCo com meta checada no build |
| Estilo | Spotless (google-java-format) + Checkstyle | Rodam no `validate`, antes de compilar: código fora do padrão nem chega a compilar |

## Rodando em 1 minuto

Só precisa de Docker. Não é preciso ter Java nem Maven instalados.

```bash
git clone https://github.com/jamangueira7/goomer-menu-java.git && cd goomer-menu-java
docker compose up -d --build
curl -s http://localhost:8092/api/v1/restaurants/1/menu
```

O primeiro `build` baixa as dependências do Maven e leva alguns minutos; os seguintes usam o cache.

| Endereço | O que é |
| --- | --- |
| http://localhost:8092/api/v1 | API |
| http://localhost:8092/docs | Documentação OpenAPI interativa (só com `APP_ENV=dev`, o padrão) |
| http://localhost:8028 | Mailpit, a caixa de entrada dos e-mails de teste |

O `.env` é opcional, porque o compose já traz valores de desenvolvimento. Para mudar algo, copie o `.env.example`.

**Dados de exemplo criados pelo seed**

- Restaurante 1, "Bar do João", no fuso `America/Sao_Paulo`.
- Admin `admin@bardojoao.com`, senha `goomer123`.
- Happy hour do chopp pela metade do preço, de segunda a sexta, das 18:00 às 20:00.
- Feijoada que só aparece no cardápio aos sábados, das 11:00 às 16:00.

Para criar outro admin: `make create-admin EMAIL=ana@bar.com PASSWORD=segredo123 NAME="Ana"`. Sem `make`:
`docker compose run --rm migrate create-admin --email=ana@bar.com --password=segredo123 --name=Ana`.

**O que sobe no compose**

| Serviço | O que faz |
| --- | --- |
| `db` | Postgres 16 com healthcheck, sem porta exposta no host (`docker compose exec db psql -U goomer`) |
| `migrate` | A mesma imagem da API com o comando `seed`: roda as migrations do Flyway e o seed, e encerra |
| `api` | Sobe só depois que o `migrate` termina com sucesso |
| `mailpit` | Recebe os e-mails por SMTP na porta 1025 |
| `test` | Perfil `test`: Maven e JDK 21, com o socket do Docker para o Testcontainers e o `~/.m2` num volume |

## Rotas

Todas ficam sob `/api/v1`. Só o cardápio e as rotas de login e de recuperação de senha dispensam token. Todas as
outras exigem `Authorization: Bearer <token>` e só enxergam dados do restaurante do usuário logado.

| Método | Rota | O que faz |
| --- | --- | --- |
| `GET` | `/restaurants/{id}/menu` | **Cardápio público**: produtos visíveis e disponíveis agora, por categoria, com a promoção ativa |
| `POST` | `/auth/login` | Troca e-mail e senha por um JWT válido por 1 hora |
| `POST` | `/auth/forgot-password` | Envia o e-mail de redefinição de senha (sempre responde 202) |
| `POST` | `/auth/reset-password` | Define a nova senha com o token do e-mail |
| `GET` `POST` | `/products` | Lista (filtros `category` e `visible`, paginação) e cria produtos |
| `GET` `PUT` `DELETE` | `/products/{id}` | Detalha, altera e exclui um produto |
| `PATCH` | `/products/{id}/visibility` | Mostra ou esconde o produto no cardápio |
| `PUT` | `/products/order` | Define a ordem dos produtos no cardápio |
| `GET` `POST` | `/promotions` | Lista (filtro `productId`) e cria promoções |
| `GET` `PUT` `DELETE` | `/promotions/{id}` | Detalha, altera e exclui uma promoção |
| `GET` `POST` | `/users` | Lista e cria usuários do restaurante |
| `DELETE` | `/users/{id}` | Exclui um usuário |
| `GET` | `/users/{id}/audit-logs` | Log de auditoria do usuário por período (`dateIni`, `dateEnd` opcional, paginação) |

Os erros seguem o [Problem Details (RFC 9457)](https://www.rfc-editor.org/rfc/rfc9457), com o detalhe de cada campo
em `errors`. JSON malformado dá 400, regra de negócio violada dá 422, conflito de horário dá 409, id inexistente ou não
numérico dá 404 e método errado numa rota que existe dá 405, com o cabeçalho `Allow`.

## Passo a passo com curl

**1. Ver o cardápio, sem token.** Numa quarta-feira às 18:30 em São Paulo, a resposta é esta (resumida):

```json
{
  "restaurant": { "id": 1, "name": "Bar do João", "timezone": "America/Sao_Paulo" },
  "generatedAt": "2026-12-02T18:30:00-03:00",
  "categories": [
    {
      "key": "bebidas",
      "name": "Bebidas",
      "products": [
        {
          "id": 1, "name": "Chopp 300 ml", "price": 1400,
          "promotion": { "description": "Happy hour: chopp pela metade do preço", "price": 700, "endsAt": "20:00" }
        },
        { "id": 2, "name": "Refrigerante lata", "price": 700, "promotion": null }
      ]
    }
  ]
}
```

Preços são inteiros em centavos (`1400` = R$ 14,00). Fora do horário, `promotion` vem `null`.

**2. Entrar e guardar o token.**

```bash
API=http://localhost:8092/api/v1
TOKEN=$(curl -s -X POST $API/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"admin@bardojoao.com","password":"goomer123"}' | sed -E 's/.*"accessToken":"([^"]+)".*/\1/')
```

**3. Criar um produto que só é vendido às sextas à noite.** Dias da semana vão de 0 (domingo) a 6 (sábado). As
categorias são `entradas`, `pratos_principais`, `sobremesas` e `bebidas`.

```bash
curl -s -X POST $API/products -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"name":"Caipirinha","price":2200,"category":"bebidas","availability":[{"weekday":5,"start":"17:00","end":"23:45"}]}'
```

**4. Criar uma promoção para ele.** Use o `id` devolvido no passo anterior. A API responde 409 se o horário se
sobrepuser a outra promoção do mesmo produto, e 422 se o preço não for menor que o normal.

```bash
curl -s -X POST $API/promotions -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"productId":8,"description":"Sexta da caipirinha","price":1500,"windows":[{"weekday":5,"start":"18:00","end":"20:00"}]}'
```

**5. Filtrar, paginar e ordenar.**

```bash
curl -s "$API/products?category=bebidas&visible=true&page=1&perPage=20" -H "Authorization: Bearer $TOKEN"
curl -s -X PUT $API/products/order -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' -d '{"ids":[2,1]}'
```

**6. Ver o log de auditoria do admin.** Toda escrita acima ficou registrada com o de/para, o IP e a hora local.
`dateIni` é obrigatório; sem `dateEnd`, a consulta vai até agora. Os dias valem no fuso do restaurante.

```bash
curl -s "$API/users/1/audit-logs?dateIni=$(date +%F)" -H "Authorization: Bearer $TOKEN"
curl -s "$API/users/1/audit-logs?dateIni=2026-11-25&dateEnd=2026-11-26&page=1&perPage=50" -H "Authorization: Bearer $TOKEN"
```

Cada item traz `action` (ex.: `promotion.created`), `entityType`, `entityId`, `changes`, `ip` e `createdAt`. Senha,
hash e tokens nunca entram no log.

### Recuperar a senha pelo Mailpit

Como o projeto não tem front-end, o link do e-mail não abre nenhuma tela. Copie o token do link e envie para a API:

```bash
curl -s -X POST $API/auth/forgot-password -H 'Content-Type: application/json' -d '{"email":"admin@bardojoao.com"}'
# Abra http://localhost:8028, veja o e-mail "Redefinição de senha" e copie o valor de token=...

curl -s -o /dev/null -w '%{http_code}\n' -X POST $API/auth/reset-password -H 'Content-Type: application/json' \
  -d '{"token":"COLE_O_TOKEN_AQUI","password":"nova-senha-123"}'   # 204; 422 se usado, vencido ou inválido
```

Para pegar o token sem abrir o navegador, use a API do Mailpit:

```bash
curl -s "http://localhost:8028/api/v1/search?query=to:admin@bardojoao.com" \
  | sed -E 's/.*"ID":"([^"]+)".*/\1/' | xargs -I{} curl -s http://localhost:8028/api/v1/message/{} \
  | grep -oE 'token=[a-f0-9]{64}' | head -1 | cut -d= -f2
```

Mais de 5 pedidos para o mesmo e-mail ou IP em 15 minutos recebem 429, com o cabeçalho `Retry-After`.

## Arquitetura

Cada módulo (`product`, `promotion`, `menu`, `auth`, `user`, `audit`) tem as mesmas quatro camadas, e as dependências só
apontam para dentro:

```mermaid
flowchart LR
    Http["http<br/>controllers + Bean Validation"] --> Application
    Infrastructure["infrastructure<br/>JdbcClient, Nimbus, Argon2, JavaMail"] --> Application
    Application["application<br/>um caso de uso por ação<br/>(Java puro)"] --> Domain["domain<br/>entidades, records e enums<br/>(Java puro)"]
    Infrastructure --> Domain
    Bootstrap["bootstrap<br/>ApplicationConfig + WebConfig"] -.-> Http
    Bootstrap -.-> Infrastructure
    Bootstrap -.-> Application
```

```
com.goomer.menu.<módulo>.domain           entidades, objetos de valor (record/enum) e interfaces de repositório
com.goomer.menu.<módulo>.application      casos de uso (CreatePromotionUseCase, GetMenuUseCase...) com DTOs em record
com.goomer.menu.<módulo>.infrastructure   JdbcClient, Nimbus (JWT), Argon2PasswordEncoder, JavaMailSender
com.goomer.menu.<módulo>.http             controllers e corpos validados (Bean Validation + OpenAPI)
com.goomer.menu.shared                    Money, Weekday, TimeOfDay, TimeWindow, Timezone, Clock, Auditor, Problem Details
com.goomer.menu.bootstrap                 ApplicationConfig (único ponto de composição), WebConfig, Commands (seed)
src/main/resources/db/migration           migrations do Flyway com SQL escrito à mão
```

- **domain e application não têm Spring.** Nenhuma anotação, nenhum import. Os casos de uso são `final class` com
  construtor, e o `ApplicationConfig` os cria com `new`. O ArchUnit garante isso a cada `mvn test`, junto com outras
  regras: application não conhece infraestrutura, HTTP, Jackson nem `java.sql`; infraestrutura e HTTP não se conhecem.
- **A hora vem de um `Clock` do domínio.** É uma interface de um método (`Instant now()`), e não o
  `java.time.Clock`, que é uma classe abstrata com fuso. O caso de uso converte o "agora" para o fuso do restaurante
  (`Timezone.localize`) e passa dia e hora locais para a consulta. Nos testes, o relógio é fixo.
- **O banco é a segunda linha de defesa:** `ENUM` de categoria, `CHECK` nos horários, `EXCLUDE USING gist` contra
  janelas sobrepostas, `ON DELETE CASCADE` e e-mail único.
- **Um único guarda JWT:** duas `SecurityFilterChain`. A primeira cobre só `/products/**`, `/promotions/**` e
  `/users/**`, com o resource server do Spring Security; a segunda libera o resto. Não há lista de exceções.

## Regras de negócio e decisões

O enunciado deixa alguns pontos em aberto. Estas foram as decisões, iguais nas três versões do projeto:

| Situação | O que a API faz |
| --- | --- |
| "Intervalo mínimo de 15 minutos" | Minutos só em 00, 15, 30 ou 45, e o fim pelo menos 15 minutos depois do início. A maior janela vai até 23:45 |
| Promoção que vira a meia-noite (22:00 às 02:00) | Recusa com 422. Basta cadastrar uma janela em cada dia |
| Duas promoções do mesmo produto no mesmo horário | Recusa com 409. Janelas que só se encostam (18:00–20:00 e 20:00–21:00) são aceitas |
| Preço promocional maior ou igual ao normal | Recusa com 422. Se o preço normal cair depois, a promoção só é revalidada no próximo `PUT` |
| Horário de disponibilidade do produto | Janelas opcionais; sem janela, o produto está sempre disponível |
| Preço | Inteiro em centavos e um objeto de valor `Money`, nunca ponto flutuante |
| Excluir produto que tem promoção | As promoções dele são excluídas junto |
| Troca de senha | Tokens JWT antigos continuam válidos até vencer, no máximo 1 hora |
| `"price": "10"` (texto no lugar de número) | 422. O Jackson foi configurado para não converter tipos em silêncio |
| Log de auditoria | Uma linha por escrita, na mesma transação: se o log falha, a escrita é desfeita |
| Autor do log | `actor_user_id` sem chave estrangeira, para o log sobreviver à exclusão do usuário; o e-mail é copiado na hora |
| Período do log | Dias inclusivos no fuso do restaurante; sem `dateEnd`, vai até agora |

Decisões só desta trilha:

| Situação | O que a API faz |
| --- | --- |
| Migrations | Flyway, e não um ORM: no Java, o Hibernate só gera o esquema, sem versionar. As migrations são o mesmo SQL das outras trilhas |
| Corpo vazio | Vira `{}`, e o Bean Validation lista os campos obrigatórios que faltam (422), como no TS |
| Tipo errado em mais de um campo | O Jackson para no primeiro erro de tipo, então `errors` traz só esse campo. Campos ausentes vêm todos |
| Token inválido numa rota pública | É ignorado: o resource server só roda no grupo de rotas protegidas |

## Testes e qualidade

| Nível | Pacote de teste | Testes | O que cobre |
| --- | --- | --- | --- |
| Unitário | `unit` | 52 | Regras do domínio, sem banco nem Spring, em milissegundos |
| Caso de uso | `usecase` | 41 | Dublês em memória e relógio fixo em fusos diferentes (São Paulo, Tóquio, Nova York) |
| Arquitetura | `architecture` | 5 | Regras do ArchUnit: domínio puro, aplicação sem framework, camadas de fora sem se conhecerem |
| Integração | `integration` | 19 | Repositórios `JdbcClient` contra Postgres real (Testcontainers), incluindo o `EXCLUDE`, os `CHECK` e o rollback do log |
| Ponta a ponta | `e2e` | 18 | Contexto Spring inteiro pelo MockMvc (com o filtro do Spring Security), banco de teste e Mailpit de verdade |

Os testes de ponta a ponta são o porte dos testes do TS e do PHP juntos: mesmas rotas, mesmos códigos, as mesmas
mensagens, e os casos que só o PHP tinha (log com visibilidade e exclusão de promoção, paginação do log, datas
inválidas campo a campo). É o critério de aceite comum às trilhas.

| Comando | O que faz |
| --- | --- |
| `make test` | `mvn verify`: Spotless, Checkstyle, os quatro níveis, o ArchUnit e a meta de cobertura |
| `make test-unit` / `make test-integration` | Unitário, caso de uso e arquitetura (Surefire) / integração e ponta a ponta (Failsafe) |
| `make lint` | Spotless (google-java-format), Checkstyle e ArchUnit |
| `make coverage` | `mvn verify` e o resumo por camada (`bin/coverage.sh`); o JaCoCo falha abaixo de 90% |
| `make up` / `make down` / `make logs` | Sobe, derruba e acompanha a API |

Sem `make`, os mesmos comandos rodam pelo compose. Por exemplo:
`docker compose --profile test run --rm test ./mvnw -B verify`. Se o grupo do socket do Docker não for o 999, defina
`DOCKER_GID` (`stat -c %g /var/run/docker.sock`).

Resultado medido no último `mvn verify` (JaCoCo, unitário a ponta a ponta somados):

| Camada | Linhas | Ramos |
| --- | --- | --- |
| domain | 99,3% | 100% |
| application | 99,4% | 100% |
| infrastructure | 98,4% | 78,0% |
| http | 93,5% | 64,9% |
| bootstrap | 52,0% | 7,7% (o seed e o `create-admin` rodam no compose, não nos testes) |

As 5 linhas que faltam em domínio e aplicação são defensivas: o `catch` de "o JDK não tem SHA-256" e construtores de
exceção que nenhum fluxo usa. Spotless, Checkstyle e ArchUnit sem pendências.

## Desafios técnicos

**Spring Boot sem Spring no domínio.** O caminho natural do Spring é anotar tudo com `@Service` e `@Repository`. Aqui
os casos de uso são classes comuns, e o `ApplicationConfig` cria cada um com `new`, recebendo as implementações. Os
controllers são os únicos `@RestController`. O ArchUnit transforma a regra em teste: se alguém puser um `import
org.springframework` no domínio ou na aplicação, o build quebra.

**O Jackson 3 converte tipos em silêncio.** O Spring Boot 4 já vem com o Jackson 3, que por padrão aceita
`"price": "10"` como `10` e `"email": 1` como `"1"`. O `WebConfig` declara o próprio `JsonMapper` com a coerção
desligada para texto, inteiro, decimal, booleano e texto vazio. O erro de tipo vira 422 com o caminho do campo
(`availability[0].weekday`) e a mesma mensagem do TS ("Precisa ser do tipo inteiro.").

**Corpo vazio no Spring é 400, não 422.** Sem corpo, o Spring nem chega a validar. Um `RequestBodyAdvice` troca o
corpo vazio por `{}`, e o Bean Validation lista todos os campos obrigatórios que faltam.

**O 422 mudou de nome.** O Spring 7 segue a RFC 9110 e chama o 422 de "Unprocessable Content". O `title` do Problem
Details sai de uma tabela própria, para ficar igual ao PHP e ao TS ("Unprocessable Entity").

**O guarda JWT só no grupo protegido.** Em vez de uma lista de rotas liberadas, há duas `SecurityFilterChain`: a
primeira casa só `/products/**`, `/promotions/**` e `/users/**` e liga o resource server; a segunda libera o resto.
O 401 sai de um `AuthenticationEntryPoint` que escreve o mesmo Problem Details, com `WWW-Authenticate: Bearer`.

**Vencimento do token com o relógio da aplicação.** O `JwtTimestampValidator` do Spring Security usa um
`java.time.Clock` e aceita 60 segundos de folga. Um adaptador liga o validador ao `Clock` do domínio, e a folga foi
zerada. Assim o teste "token vencido" avança o relógio fixo 61 minutos, sem esperar.

**Transação sem passar conexão de mão em mão.** O `Auditor` roda a escrita e o `record()` dentro de
`TransactionManager.run`, implementado com o `TransactionTemplate`. O `JdbcClient` pega a conexão da transação
corrente sozinho, e as transações internas dos repositórios (produto e janelas) entram na de fora. Um teste de
integração força o INSERT do log a falhar (IP inválido para `inet`) e confere que o produto também não foi gravado.

**`::` não convive com parâmetros nomeados.** O `JdbcClient` entende `:nome` como parâmetro, então o cast curto do
Postgres (`$1::time`) vira `CAST(? AS time)` em todo o SQL. Parâmetros nomeados ficam só onde há listas (`IN (:ids)`).

**O 23P01 chega embrulhado.** O Spring traduz a violação do `EXCLUDE USING gist` num `DataIntegrityViolationException`
genérico. O repositório procura o SQLSTATE `23P01` na cadeia de causas e devolve o mesmo 409 da checagem do domínio.

**Uma imagem, três comandos.** O serviço `migrate` usa a mesma imagem da API com o argumento `seed`: o `main` sobe o
Spring sem servidor web, com o perfil `migrate`, que liga o Flyway. As migrations rodam, o seed usa os próprios casos
de uso, e o processo encerra. O `create-admin` é o mesmo jar com outro argumento.

**Testcontainers dentro de um container, e um bug que derrubou o Docker.** O serviço `test` monta o
`/var/run/docker.sock` e entra no grupo dono dele (`group_add`); o Postgres nasce como container irmão e é acessado
pelo gateway da rede. Na primeira versão, o `TestDatabase` chamava `url()` dentro da própria inicialização, e `url()`
chamava a inicialização de novo: cada volta subia mais um Postgres. Dezenas de containers depois, o daemon do Docker
reiniciou. A correção foi ler a URL direto do container ainda dentro da inicialização.

**O cache do Maven num volume.** Volume nomeado nasce com dono root, e os testes rodam com o usuário 1000. A etapa
`build` do Dockerfile cria o `~/.m2` com o dono certo, e o Docker copia essa permissão para o volume na primeira vez.

**Outras escolhas**

- **IP de origem nos testes:** os testes de ponta a ponta usam MockMvc, e não uma porta de verdade, para escolher o IP
  de cada requisição (o limite de 429 por IP é testado assim), como o `app.inject` do TS.
- **Portas:** a API usa a 8092 e o Mailpit a 8028, para conviver com as versões PHP (8090 e 8026) e TS (8091 e 8027).
  O projeto do compose se chama `goomer-java`, com volumes próprios.

## Comparando com as versões PHP e TypeScript

As três versões têm o mesmo contrato, o mesmo esquema e os mesmos testes de ponta a ponta. O que muda é o custo de
cada garantia:

| Tema | [PHP](https://github.com/jamangueira7/goomer-menu-php) | [TypeScript](https://github.com/jamangueira7/goomer-menu-ts) | Java |
| --- | --- | --- | --- |
| HTTP | Slim 4 | Fastify 5 | Spring Boot 4.2 (Web MVC) |
| SQL | PDO | `pg` | `JdbcClient` |
| Migrations | Doctrine Migrations | Prisma Migrate | Flyway |
| Injeção de dependência | PHP-DI | À mão (`container.ts`) | Spring, com `new` num `@Configuration` |
| Autenticação | Middleware Slim + `firebase/php-jwt` | Hook do Fastify + `jose` | Spring Security (resource server) |
| Arquitetura checada por | Deptrac | dependency-cruiser | ArchUnit |
| Testes de ponta a ponta | Requisições PSR-7 direto na app Slim | `app.inject` | MockMvc com contexto real |

O Java foi a trilha com mais configuração para chegar no mesmo comportamento: coerção do Jackson, corpo vazio, título
do 422, folga do JWT. Em troca, o Spring Security e o `TransactionTemplate` resolveram de graça o que no TS pediu
`AsyncLocalStorage` e um hook próprio, e os `record` deixaram os objetos de valor mais curtos que nas outras duas.
