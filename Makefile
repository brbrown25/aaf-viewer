.PHONY: all run package build test check format coverage clean screenshots docs docs-serve

all: check

run:
	./gradlew :app:run

package:
	./gradlew :app:packageApp
	@echo "The app is in app/build/package/app-image"

build:
	./gradlew assemble

test:
	./gradlew test

check:
	./gradlew check

format:
	./gradlew spotlessApply

coverage:
	./gradlew jacocoTestReport jacocoTestCoverageVerification
	@echo "Report: core/build/reports/jacoco/test/html/index.html"

clean:
	./gradlew clean

# Draws the window again and replaces every image in the docs with the new one.
screenshots:
	./gradlew :app:test --rerun
	@set -e; for image in docs/content/images/*.png; do \
		cp "app/build/screenshots/$$(basename "$$image")" "$$image"; \
	done
	@git status --short docs/content/images

# Docs. These targets keep a private virtualenv in .venv, because a globally installed mkdocs does
# not have the Material theme.
VENV := .venv
DOCS_STAMP := $(VENV)/.docs-requirements

# The published site uses the exact versions in docs/requirements.txt, which need Python 3.12.
$(DOCS_STAMP): docs/requirements.in
	python3 -m venv $(VENV)
	$(VENV)/bin/pip install --quiet -r docs/requirements.in
	@touch $@

docs: $(DOCS_STAMP)
	cd docs && ../$(VENV)/bin/mkdocs build --strict --site-dir ../build/docs-site

docs-serve: $(DOCS_STAMP)
	cd docs && ../$(VENV)/bin/mkdocs serve
