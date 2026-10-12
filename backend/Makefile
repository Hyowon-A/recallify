.DEFAULT_GOAL := help

MVN ?= ./mvnw
COMPOSE ?= docker compose

.PHONY: help build test unit-test-coverage up down logs ps scan

help:
	@printf '%s\n' \
	  'Local Docker:      make build | up | down | logs | ps' \
	  'Backend tests:     make test' \
	  'Test coverage:     make unit-test-coverage (summary + HTML report)' \
	  'Dependency scan:   make scan (runtime dependencies via OSV-Scanner; needs Docker)' \
	  'Overrides:         MVN=... COMPOSE=...'

build:
	$(COMPOSE) build

test:
	$(MVN) --batch-mode --no-transfer-progress test

unit-test-coverage:
	$(MVN) --batch-mode --no-transfer-progress verify
	@awk -F, 'NR > 1 { im += $$4; ic += $$5; bm += $$6; bc += $$7; lm += $$8; lc += $$9 } END { printf "Instruction coverage: %.1f%%\nBranch coverage: %.1f%%\nLine coverage: %.1f%%\n", 100 * ic / (im + ic), 100 * bc / (bm + bc), 100 * lc / (lm + lc) }' target/site/jacoco/jacoco.csv
	@printf 'HTML report: target/site/jacoco/index.html\n'

up:
	$(COMPOSE) up --build -d

down:
	$(COMPOSE) down

logs:
	$(COMPOSE) logs -f backend

ps:
	$(COMPOSE) ps


OSV_SCANNER ?= ghcr.io/google/osv-scanner:v2.2.3

scan:
	$(MVN) --batch-mode --no-transfer-progress org.cyclonedx:cyclonedx-maven-plugin:2.9.1:makeBom -DoutputFormat=json -DincludeTestScope=false
	docker run --rm -v "$(CURDIR)/target:/scan:ro" -v "$(CURDIR)/osv-scanner.toml:/osv-scanner.toml:ro" $(OSV_SCANNER) scan source --config /osv-scanner.toml -L /scan/bom.json
