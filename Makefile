SHELL := /bin/bash
BACKEND_DIR := backend
FRONTEND_DIR := frontend

.PHONY: setup db-up db-down backend frontend test build clean

setup:
	cp -n .env.example .env || true
	$(MAKE) db-up
	cd $(FRONTEND_DIR) && pnpm install

db-up:
	docker compose up --wait mysql

db-down:
	docker compose stop mysql

backend:
	@test -f .env || cp .env.example .env
	@set -a; . ./.env; set +a; \
	export SPRING_PROFILES_ACTIVE="$${SPRING_PROFILES_ACTIVE:-dev}"; \
	cd $(BACKEND_DIR) && ./mvnw -DskipTests install && ./mvnw spring-boot:run -pl meridian-server

frontend:
	cd $(FRONTEND_DIR) && pnpm dev

test:
	cd $(BACKEND_DIR) && ./mvnw verify
	cd $(FRONTEND_DIR) && pnpm test

build:
	cd $(BACKEND_DIR) && ./mvnw clean package
	cd $(FRONTEND_DIR) && pnpm build

clean:
	cd $(BACKEND_DIR) && ./mvnw clean
	rm -rf $(FRONTEND_DIR)/dist $(FRONTEND_DIR)/coverage
