#!/usr/bin/env bash
# Filsikkerhetssjekk for Media Vault.
#
# Finner ALLE steder i kildekoden som kan slette, endre, flytte eller skrive filer,
# og sammenligner med den godkjente lista i tools/file-safety-allowlist.txt.
# Bygget stopper hvis noe er lagt til, fjernet eller flyttet uten at lista er oppdatert.
# Hvert godkjent sted er beskrevet i lista med hvilken brukerhandling som utløser det.
set -euo pipefail
cd "$(dirname "$0")/.."

PATTERN='\.delete\(|deleteRecursively|createTrashRequest|createDeleteRequest|createWriteRequest|createFavoriteRequest|outputStream\(|openOutputStream|FileOutputStream|FileWriter|RandomAccessFile|renameTo|copyRecursively|mkdirs?\(|openWrite|writeText|writeBytes|appendText|appendBytes|Files\.(write|delete|move|copy)|"rw[at]?"|"wt?"|"wa"|resolver\.(update|insert|delete|bulkInsert)|contentResolver\.(update|insert|delete|bulkInsert)|setLastModified|setReadable|setWritable|saveAttributes|applyEdit|Renderer\.write|renderer\.write|openFile\(|\.rm\(|\.rmdir\(|share\.mkdir|\.rename\(|createNewFile'

found=$(grep -rnoE "$PATTERN" app/src/main/java \
  | awk -F: '{ f=$1; sub(/^app\/src\/main\/java\/no\/kilemann\/mediavault\//, "", f); print f "|" $3 }' \
  | sort | uniq -c | awk '{ printf "%s|%s\n", $2, $1 }')

expected=$(grep -vE '^\s*(#|$)' tools/file-safety-allowlist.txt | cut -d'|' -f1-3 | sort)

if [ "$found" != "$expected" ]; then
  echo "::error::Filsikkerhetssjekk feilet: kode som kan slette/endre/skrive filer er endret."
  echo "Funnet i koden (fil|kall|antall):"
  echo "$found"
  echo
  echo "Godkjent i tools/file-safety-allowlist.txt:"
  echo "$expected"
  echo
  diff <(echo "$expected") <(echo "$found") || true
  exit 1
fi
echo "Filsikkerhetssjekk OK: $(echo "$found" | wc -l) godkjente steder, ingen nye."
