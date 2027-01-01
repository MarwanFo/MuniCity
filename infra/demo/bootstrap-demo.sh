#!/bin/sh
# Génère un fichier .env local de démonstration avec des secrets aléatoires (jamais versionnés).
set -eu

rand_hex() {
  openssl rand -hex 24
}

if [ ! -f ".env.example" ]; then
  echo ".env.example introuvable" >&2
  exit 1
fi

if [ ! -f ".env" ]; then
  DB_PASS="$(rand_hex)"
  BROKER_PASS="$(rand_hex)"
  sed \
    -e "s/CHANGE_ME_DEMO_DB_PASSWORD/$DB_PASS/g" \
    -e "s/CHANGE_ME_DEMO_BROKER_PASSWORD/$BROKER_PASS/g" \
    .env.example > .env
  {
    echo ""
    echo "NOTIFICATION_DB_PASSWORD=$(rand_hex)"
    echo "TAX_DB_PASSWORD=$(rand_hex)"
    echo "PAYMENT_DB_PASSWORD=$(rand_hex)"
    echo "GRAFANA_ADMIN_PASSWORD=$(rand_hex)"
  } >> .env
  echo "OK: .env généré avec des secrets aléatoires locaux."
else
  echo "INFO: .env déjà présent (conservé sans écrasement)."
fi
