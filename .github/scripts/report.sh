#!/usr/bin/env bash
# report.sh <title> <file> [max_chunks]: publish a text file as neutral check runs (readable through the API)
set -euo pipefail
title="$1"; file="$2"; max="${3:-6}"
split -b 60000 -d -a 3 "$file" /tmp/chunk_
i=0
for c in /tmp/chunk_*; do
  [ "$i" -ge "$max" ] && break
  jq -n --arg n "$title #$i" --arg sha "$GITHUB_SHA" --rawfile t "$c" \
    '{name:$n,head_sha:$sha,status:"completed",conclusion:"neutral",output:{title:$n,summary:"diagnostics",text:$t}}' \
    | gh api "repos/$GITHUB_REPOSITORY/check-runs" --input - --jq .id
  i=$((i+1))
done
rm -f /tmp/chunk_*
