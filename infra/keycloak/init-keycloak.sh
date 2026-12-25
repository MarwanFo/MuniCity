#!/bin/sh
# Provisionnement idempotent des secrets clients et du citoyen de démonstration Keycloak (B04).
# Lit tous les secrets et mots de passe depuis les variables d'environnement (.env non versionné).
# Usage : sh infra/keycloak/init-keycloak.sh (exécuté depuis le conteneur keycloak ou avec kcadm.sh).

set -eu

KCADM="${KCADM:-/opt/keycloak/bin/kcadm.sh}"
KEYCLOAK_URL="${KEYCLOAK_URL:-http://127.0.0.1:8080}"
REALM="${KEYCLOAK_REALM:-municity}"

: "${KEYCLOAK_ADMIN:?KEYCLOAK_ADMIN manquant}"
: "${KEYCLOAK_ADMIN_PASSWORD:?KEYCLOAK_ADMIN_PASSWORD manquant}"
: "${MUNICITY_OIDC_CLIENT_SECRET:?MUNICITY_OIDC_CLIENT_SECRET manquant}"
: "${MUNICITY_GATEWAY_CLIENT_SECRET:?MUNICITY_GATEWAY_CLIENT_SECRET manquant}"
: "${CORE_SERVICE_CLIENT_SECRET:?CORE_SERVICE_CLIENT_SECRET manquant}"
: "${PAYMENT_SERVICE_CLIENT_SECRET:?PAYMENT_SERVICE_CLIENT_SECRET manquant}"
: "${ADMIN_CLIENT_SECRET:?ADMIN_CLIENT_SECRET manquant}"
: "${DEMO_CITIZEN_PASSWORD:?DEMO_CITIZEN_PASSWORD manquant (12 caractères min.)}"

DEMO_CITIZEN_USERNAME="${DEMO_CITIZEN_USERNAME:-citoyen.demo}"
DEMO_CITIZEN_EMAIL="${DEMO_CITIZEN_EMAIL:-citoyen@example.test}"
DEMO_CITIZEN_ID="${DEMO_CITIZEN_ID:-cit-42}"

"$KCADM" config credentials \
  --server "$KEYCLOAK_URL" \
  --realm master \
  --user "$KEYCLOAK_ADMIN" \
  --password "$KEYCLOAK_ADMIN_PASSWORD" >/dev/null

set_client_secret() {
  cid="$1"
  secret="$2"
  internal_id="$("$KCADM" get clients -r "$REALM" -q "clientId=$cid" --fields id --format csv --noquotes)"
  if [ -z "$internal_id" ]; then
    echo "Client introuvable : $cid" >&2
    exit 1
  fi
  "$KCADM" update "clients/$internal_id" -r "$REALM" -s "secret=$secret" >/dev/null
}

assign_service_role() {
  cid="$1"
  target_client="$2"
  role_name="$3"
  "$KCADM" add-roles -r "$REALM" \
    --uusername "service-account-$cid" \
    --cclientid "$target_client" \
    --rolename "$role_name" >/dev/null 2>&1 || true
}

set_client_secret "municity-core" "$MUNICITY_OIDC_CLIENT_SECRET"
set_client_secret "municity-gateway" "$MUNICITY_GATEWAY_CLIENT_SECRET"
set_client_secret "core-service-client" "$CORE_SERVICE_CLIENT_SECRET"
set_client_secret "payment-service-client" "$PAYMENT_SERVICE_CLIENT_SECRET"
set_client_secret "municity-admin-client" "$ADMIN_CLIENT_SECRET"

assign_service_role "core-service-client" "municity-api" "SERVICE_INTERNE"
assign_service_role "payment-service-client" "municity-api" "SERVICE_INTERNE"
assign_service_role "municity-admin-client" "realm-management" "manage-users"
assign_service_role "municity-admin-client" "realm-management" "view-realm"

existing_user="$("$KCADM" get users -r "$REALM" -q "username=$DEMO_CITIZEN_USERNAME" --fields id --format csv --noquotes)"
if [ -z "$existing_user" ]; then
  "$KCADM" create users -r "$REALM" \
    -s "username=$DEMO_CITIZEN_USERNAME" \
    -s "email=$DEMO_CITIZEN_EMAIL" \
    -s "emailVerified=true" \
    -s "enabled=true" \
    -s "firstName=Amina" \
    -s "lastName=Demo" \
    -s "attributes.citizenId=[\"$DEMO_CITIZEN_ID\"]" >/dev/null
  existing_user="$("$KCADM" get users -r "$REALM" -q "username=$DEMO_CITIZEN_USERNAME" --fields id --format csv --noquotes)"
else
  "$KCADM" update "users/$existing_user" -r "$REALM" \
    -s "email=$DEMO_CITIZEN_EMAIL" \
    -s "emailVerified=true" \
    -s "enabled=true" \
    -s "attributes.citizenId=[\"$DEMO_CITIZEN_ID\"]" >/dev/null
fi

"$KCADM" set-password -r "$REALM" --userid "$existing_user" --new-password "$DEMO_CITIZEN_PASSWORD" >/dev/null
"$KCADM" add-roles -r "$REALM" --uusername "$DEMO_CITIZEN_USERNAME" --rolename "CITOYEN" >/dev/null 2>&1 || true

echo "OK: Keycloak realm '$REALM' initialisé."
echo "DEMO_CITIZEN_USERNAME=$DEMO_CITIZEN_USERNAME"
echo "DEMO_CITIZEN_ID=$DEMO_CITIZEN_ID"
echo "DEMO_CITIZEN_SUB=$existing_user"

