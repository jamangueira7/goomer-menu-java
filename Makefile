# Atalhos para quem não conhece a stack: tudo roda em containers (não precisa de Java nem Maven no host).
COMPOSE = docker compose
TEST = $(COMPOSE) --profile test run --rm test

.PHONY: up down logs test test-unit test-integration coverage lint fix create-admin

up: ## Sobe db, migrate (Flyway + seed), api (localhost:8092) e mailpit (localhost:8028)
	$(COMPOSE) up -d --build

down: ## Derruba os containers (o volume do banco fica)
	$(COMPOSE) down

logs: ## Acompanha os logs da API
	$(COMPOSE) logs -f api

test: ## Tudo: lint, arquitetura, os quatro níveis de teste e a meta de cobertura (mvn verify)
	$(TEST) ./mvnw -B verify

test-unit: ## Unitário, caso de uso e arquitetura (sem banco)
	$(TEST) ./mvnw -B test

test-integration: ## Integração e ponta a ponta (Postgres via Testcontainers + Mailpit)
	$(TEST) ./mvnw -B verify -DskipUTs -Djacoco.skip=true

coverage: ## Cobertura de domain e application (meta: 90%, o JaCoCo falha abaixo disso) e o resumo
	$(TEST) sh -c './mvnw -B verify && bin/coverage.sh'

lint: ## Spotless (google-java-format), Checkstyle e ArchUnit
	$(TEST) ./mvnw -B spotless:check checkstyle:check test -Dtest=ArchitectureTest -Djacoco.skip=true

fix: ## Formata o código com o google-java-format
	$(TEST) ./mvnw -B spotless:apply

create-admin: ## Ex.: make create-admin EMAIL=ana@bar.com PASSWORD=segredo123 NAME="Ana" RESTAURANT=1
	$(COMPOSE) run --rm migrate create-admin --email="$(EMAIL)" --password="$(PASSWORD)" --name="$(or $(NAME),Administrador)" --restaurant="$(or $(RESTAURANT),1)"
