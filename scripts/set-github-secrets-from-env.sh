#!/usr/bin/env bash

set -euo pipefail

ENV_FILE="${1:-.env.prod}"
ENVIRONMENT="${2:-production}"

if ! command -v gh >/dev/null 2>&1; then
  echo "gh CLI not found" >&2
  exit 1
fi

if [[ ! -f "$ENV_FILE" ]]; then
  echo "Env file not found: $ENV_FILE" >&2
  exit 1
fi

while IFS='=' read -r key value; do
  if [[ -z "${key// }" ]]; then
    continue
  fi

  if [[ "$key" == \#* ]]; then
    continue
  fi

  printf '%s' "$value" | gh secret set "$key" --env "$ENVIRONMENT"
done < "$ENV_FILE"

echo "Secrets uploaded from $ENV_FILE to environment $ENVIRONMENT"
