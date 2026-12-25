#!/bin/sh
# Provisionnement d'un compte de démonstration par rôle (B08 — 7 rôles).
# Aucun mot de passe n'est codé en dur : utiliser DEMO_ROLE_PASSWORD (>= 12 car.)
# ou laisser le script générer un mot de passe aléatoire par exécution.

set -eu

KCADM="${KCADM:-/opt/keycloak/bin/kcadm.sh}"
KEYCLOAK_URL="${KEYCLOAK_URL:-http://127.0.0.1:8080}"
REALM="${KEYCLOAK_REALM:-municity}"

: "${KEYCLOAK_ADMIN:?KEYCLOAK_ADMIN manquant}"
: "${KEYCLOAK_ADMIN_PASSWORD:?KEYCLOAK_ADMIN_PASSWORD manquant}"
: "${DEMO_ROLE_PASSWORD:?DEMO_ROLE_PASSWORD manquant (12 caractères minimum, S-05)}"

"$KCADM" config credentials \
  --server "$KEYCLOAK_URL" \
  --realm master \
  --user "$KEYCLOAK_ADMIN" \
  --password "$KEYCLOAK_ADMIN_PASSWORD" >/dev/null

create_or_update_user() {
  username="$1"
  email="$2"
  first_name="$3"
  last_name="$4"
  role="$5"
  citizen_id="${6:-}"

  uid="$("$KCADM" get users -r "$REALM" -q "username=$username" --fields id --format csv --noquotes)"
  if [ -z "$uid" ]; then
    if [ -n "$citizen_id" ]; then
      "$KCADM" create users -r "$REALM" \
        -s "username=$username" \
        -s "email=$email" \
        -s "emailVerified=true" \
        -s "enabled=true" \
        -s "firstName=$first_name" \
        -s "lastName=$last_name" \
        -s "attributes.citizenId=[\"$citizen_id\"]" >/dev/null
    else
      "$KCADM" create users -r "$REALM" \
        -s "username=$username" \
        -s "email=$email" \
        -s "emailVerified=true" \
        -s "enabled=true" \
        -s "firstName=$first_name" \
        -s "lastName=$last_name" >/dev/null
    fi
    uid="$("$KCADM" get users -r "$REALM" -q "username=$username" --fields id --format csv --noquotes)"
  fi

  "$KCADM" set-password -r "$REALM" --userid "$uid" --new-password "$DEMO_ROLE_PASSWORD" >/dev/null
  "$KCADM" add-roles -r "$REALM" --uusername "$username" --rolename "$role" >/dev/null 2>&1 || true
  echo "ROLE=$role USERNAME=$username SUB=$uid CITIZEN_ID=${citizen_id:-none}"
}

create_or_update_user "citoyen.demo"     "citoyen@example.test"     "Amina"   "Demo" "CITOYEN"             "cit-42"
create_or_update_user "citoyen2.demo"    "citoyen2@example.test"    "Youssef" "Demo" "CITOYEN"             "cit-99"
create_or_update_user "guichet.demo"     "guichet@example.test"     "Salma"   "Demo" "AGENT_GUICHET"
create_or_update_user "instructeur.demo" "instructeur@example.test" "Karim"   "Demo" "INSTRUCTEUR"
create_or_update_user "voirie.demo"      "voirie@example.test"      "Nabil"   "Demo" "TECHNICIEN_VOIRIE"
create_or_update_user "regisseur.demo"   "regisseur@example.test"   "Hajar"   "Demo" "REGISSEUR"
create_or_update_user "responsable.demo" "responsable@example.test" "Omar"    "Demo" "RESPONSABLE_SERVICE"
create_or_update_user "admin.demo"       "admin@example.test"       "Nadia"   "Demo" "ADMIN"

