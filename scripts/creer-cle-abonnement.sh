#!/usr/bin/env bash
# Crée, UNE SEULE FOIS, la paire de clés des codes d'abonnement (ECDSA P-256), avec l'openssl de Git pour Windows.
#  - cle-abonnement.properties (racine du projet, exclu de git) : clé privée, lue par le module :generateur.
#    À SAUVEGARDER ailleurs (clé USB, coffre) : perdue, plus aucun code ne pourra être fait pour les
#    applications déjà installées.
#  - la clé publique est affichée : la recopier dans core/domain/src/main/kotlin/app/brasdroit/domain/abonnement/CleAbonnement.kt.
set -euo pipefail
cd "$(dirname "$0")/.."
if [ -e cle-abonnement.properties ]; then
  echo "cle-abonnement.properties existe déjà : rien n'est remplacé." >&2
  exit 1
fi
tmp=$(mktemp -d)
openssl ecparam -name prime256v1 -genkey -noout -out "$tmp/ec.pem"
openssl pkcs8 -topk8 -nocrypt -in "$tmp/ec.pem" -outform DER -out "$tmp/privee.der"
openssl ec -in "$tmp/ec.pem" -pubout -outform DER -out "$tmp/publique.der" 2>/dev/null
printf 'privee=%s\n' "$(base64 -w0 "$tmp/privee.der")" > cle-abonnement.properties
echo "Clé publique :"
base64 -w0 "$tmp/publique.der"; echo
rm -rf "$tmp"
