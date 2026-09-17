#!/bin/sh
# minio-lifecycle.sh
# Sets a lifecycle rule on the MinIO bucket to auto-delete objects under the
# "generated/" prefix after 30 days. Run this once after MinIO is started.
#
# Requirements: mc (MinIO Client) installed and configured with an alias.
# Usage: MINIO_ALIAS=local ./scripts/minio-lifecycle.sh
#
# Set MINIO_ALIAS to the mc alias configured for your MinIO instance.
# Default alias: "local" pointing to http://localhost:9000

ALIAS="${MINIO_ALIAS:-local}"
BUCKET="${MINIO_BUCKET:-kltn-docs}"

echo "Setting lifecycle policy: delete generated/ objects after 30 days..."
mc ilm add \
  --prefix "generated/" \
  --expiry-days 30 \
  "${ALIAS}/${BUCKET}"

echo "Done. Current lifecycle rules:"
mc ilm ls "${ALIAS}/${BUCKET}"
