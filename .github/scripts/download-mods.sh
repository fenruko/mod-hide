#!/usr/bin/env bash
# download-mods.sh <game version> <slug>...: downloads Fabric mods and their required dependencies from Modrinth to compat-mods/
set -euo pipefail
version="$1"; shift
queue=("$@"); done_ids=" P7dR8mSH mOgUt4GM " # Fabric API and Mod Menu are always installed
mkdir -p compat-mods
while [ ${#queue[@]} -gt 0 ]; do
  project="${queue[0]}"; queue=("${queue[@]:1}")
  found=$(curl -sfG -A fenruko/mod-hide "https://api.modrinth.com/v2/project/$project/version" \
    --data-urlencode 'loaders=["fabric"]' --data-urlencode "game_versions=[\"$version\"]" | jq '.[0] // empty') || true
  [ -z "$found" ] && { echo "skipped $project: nothing for $version"; continue; }
  id=$(jq -r .project_id <<< "$found")
  [[ "$done_ids" == *" $id "* ]] && continue
  done_ids+="$id "
  jq -r '(.files | map(select(.primary)) + .)[0] | [.url, .filename] | @tsv' <<< "$found" | while IFS=$'\t' read -r url file; do
    curl -sfL -A fenruko/mod-hide "$url" -o "compat-mods/$file" && echo "$project: $file"
  done
  while read -r dep; do [ -n "$dep" ] && queue+=("$dep"); done < <(jq -r '.dependencies[] | select(.dependency_type == "required") | .project_id // empty' <<< "$found")
done
