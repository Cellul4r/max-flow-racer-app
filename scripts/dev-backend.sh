#!/usr/bin/env bash
set -euo pipefail

script_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
repository_root="$(cd -- "${script_dir}/.." && pwd)"

if [[ ! -f "${repository_root}/.env.dev" ]]; then
  printf 'Missing .env.dev. Copy .env.dev.example to .env.dev and configure your local database credentials.\n' >&2
  exit 1
fi

export SPRING_CONFIG_IMPORT="file:${repository_root}/.env.dev[.properties]"
exec mvn -f "${repository_root}/backend/pom.xml" spring-boot:run -Dspring-boot.run.profiles=dev "$@"
