#!/usr/bin/env bash
set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="${PROJECT_ROOT}/.env"

if [[ ! -f "${ENV_FILE}" ]]; then
  echo "Project .env file not found" >&2
  exit 2
fi

read_env_value() {
  local key="$1"
  local value

  value="$(awk -v wanted="${key}" '
    {
      line = $0
      sub(/^[[:space:]]*export[[:space:]]+/, "", line)
      if (line ~ "^[[:space:]]*" wanted "[[:space:]]*=") {
        sub(/^[^=]*=/, "", line)
        sub(/^[[:space:]]+/, "", line)
        sub(/[[:space:]]+$/, "", line)
        print line
        exit
      }
    }
  ' "${ENV_FILE}")"

  if [[ "${value}" == \"*\" ]]; then
    value="${value:1:${#value}-2}"
  elif [[ "${value}" == \'*\' ]]; then
    value="${value:1:${#value}-2}"
  fi
  printf '%s' "${value}"
}

validate_port() {
  local name="$1"
  local value="$2"
  if [[ ! "${value}" =~ ^[0-9]+$ ]] || (( value < 1 || value > 65535 )); then
    echo "Missing or invalid ${name} in .env" >&2
    exit 2
  fi
}

SSH_HOST="$(read_env_value SSH_HOST)"
SSH_USER="$(read_env_value SSH_USER)"
SSH_PORT="$(read_env_value SSH_PORT)"
SSH_KEY_PATH="$(read_env_value SSH_KEY_PATH)"
MYSQL_LOCAL_PORT="$(read_env_value MYSQL_LOCAL_PORT)"
MYSQL_REMOTE_HOST="$(read_env_value MYSQL_REMOTE_HOST)"
MYSQL_REMOTE_PORT="$(read_env_value MYSQL_REMOTE_PORT)"
REDIS_LOCAL_PORT="$(read_env_value REDIS_LOCAL_PORT)"
REDIS_REMOTE_HOST="$(read_env_value REDIS_REMOTE_HOST)"
REDIS_REMOTE_PORT="$(read_env_value REDIS_REMOTE_PORT)"

SSH_PORT="${SSH_PORT:-22}"
MYSQL_REMOTE_HOST="${MYSQL_REMOTE_HOST:-127.0.0.1}"
REDIS_REMOTE_HOST="${REDIS_REMOTE_HOST:-127.0.0.1}"
if [[ -z "${SSH_HOST}" || -z "${SSH_USER}" ]]; then
  echo "SSH_HOST and SSH_USER must be set in .env" >&2
  exit 2
fi

validate_port SSH_PORT "${SSH_PORT}"
validate_port MYSQL_LOCAL_PORT "${MYSQL_LOCAL_PORT}"
validate_port MYSQL_REMOTE_PORT "${MYSQL_REMOTE_PORT}"
validate_port REDIS_LOCAL_PORT "${REDIS_LOCAL_PORT}"
validate_port REDIS_REMOTE_PORT "${REDIS_REMOTE_PORT}"

if ! command -v ssh >/dev/null 2>&1; then
  echo "ssh executable not found" >&2
  exit 2
fi

SSH_ARGS=(
  -N -T
  -o ExitOnForwardFailure=yes
  -o ServerAliveInterval=30
  -o ServerAliveCountMax=3
  -p "${SSH_PORT}"
  -L "127.0.0.1:${MYSQL_LOCAL_PORT}:${MYSQL_REMOTE_HOST}:${MYSQL_REMOTE_PORT}"
  -L "127.0.0.1:${REDIS_LOCAL_PORT}:${REDIS_REMOTE_HOST}:${REDIS_REMOTE_PORT}"
)

if [[ -n "${SSH_KEY_PATH}" ]]; then
  SSH_KEY_PATH="${SSH_KEY_PATH/#\~/${HOME}}"
  SSH_ARGS+=(-i "${SSH_KEY_PATH}" -o IdentitiesOnly=yes)
fi

echo "Opening MySQL and Redis SSH tunnels. Press Ctrl-C to close them."
exec ssh "${SSH_ARGS[@]}" "${SSH_USER}@${SSH_HOST}"
