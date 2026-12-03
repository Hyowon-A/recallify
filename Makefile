.DEFAULT_GOAL := help

.PHONY: help dev down test

help:
	@printf '%s\n' \
	  'make dev    start the backend (Docker) and the frontend dev server on :5173' \
	  'make down   stop the backend (database data is kept)' \
	  'make test   backend unit + integration tests, then frontend tests'

# Backend runs in the background; the frontend runs in this terminal (Ctrl-C stops it).
dev:
	$(MAKE) -C backend up
	@[ -d frontend/node_modules ] || npm --prefix frontend install
	npm --prefix frontend run dev

down:
	$(MAKE) -C backend down

test:
	cd backend && ./mvnw --batch-mode --no-transfer-progress verify
	npm --prefix frontend test
