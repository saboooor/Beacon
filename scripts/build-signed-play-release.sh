#!/usr/bin/env bash
# Keep the Play entry point and share certificate verification with the GitHub release.
set -euo pipefail
exec "$(dirname "$0")/build-signed-release.sh" --play "$@"
