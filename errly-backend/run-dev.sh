#!/usr/bin/env bash

set -euo pipefail

cd "$(dirname "$0")"

set -a
source .env.local
set +a

export RABBITMQ_HOST="${RABBITMQ_HOST:-localhost}"
export RABBITMQ_PORT="${RABBITMQ_PORT:-5672}"
export RABBITMQ_USERNAME="${RABBITMQ_USERNAME:-errly}"
export RABBITMQ_PASSWORD="${RABBITMQ_PASSWORD:-errly}"

mvn spring-boot:run -Dspring-boot.run.profiles=dev
