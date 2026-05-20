#!/usr/bin/env sh
set -eu

BASE_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
WRAPPER_PROPERTIES="$BASE_DIR/.mvn/wrapper/maven-wrapper.properties"

if [ ! -f "$WRAPPER_PROPERTIES" ]; then
  echo "[ERROR] Missing $WRAPPER_PROPERTIES" >&2
  exit 1
fi

DISTRIBUTION_URL=$(grep '^distributionUrl=' "$WRAPPER_PROPERTIES" | sed 's/^distributionUrl=//')
if [ -z "$DISTRIBUTION_URL" ]; then
  echo "[ERROR] distributionUrl not found in $WRAPPER_PROPERTIES" >&2
  exit 1
fi

DIST_FILE=$(basename "$DISTRIBUTION_URL")
MAVEN_DIR_NAME=$(printf '%s' "$DIST_FILE" | sed -E 's/-bin\.zip$//; s/\.zip$//')
CACHE_ROOT="${HOME}/.m2/wrapper/dists"
DIST_DIR="${CACHE_ROOT}/${MAVEN_DIR_NAME}"
ZIP_PATH="${DIST_DIR}/${DIST_FILE}"
MAVEN_CMD="${DIST_DIR}/${MAVEN_DIR_NAME}/bin/mvn"

if [ ! -x "$MAVEN_CMD" ]; then
  echo "[INFO] Local Maven not found. Bootstrapping Maven from:"
  echo "       $DISTRIBUTION_URL"
  mkdir -p "$DIST_DIR"
  if [ ! -f "$ZIP_PATH" ]; then
    if command -v curl >/dev/null 2>&1; then
      curl -fsSL "$DISTRIBUTION_URL" -o "$ZIP_PATH"
    elif command -v wget >/dev/null 2>&1; then
      wget -qO "$ZIP_PATH" "$DISTRIBUTION_URL"
    else
      echo "[ERROR] curl or wget is required to download Maven." >&2
      exit 1
    fi
  fi

  if command -v unzip >/dev/null 2>&1; then
    unzip -oq "$ZIP_PATH" -d "$DIST_DIR"
  else
    echo "[ERROR] unzip is required to extract Maven." >&2
    exit 1
  fi
fi

exec "$MAVEN_CMD" "$@"
