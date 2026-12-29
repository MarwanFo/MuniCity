#!/usr/bin/env bash
set -euo pipefail
prefix="municity-ci-$(openssl rand -hex 6)"
db="$prefix-db"
core="$prefix-core"
kc="$prefix-keycloak"
cleanup() {
  if [[ "$?" != 0 ]]; then
    docker logs --tail 80 "$core" 2>&1 || true
  fi
  docker rm -fv "$core" >/dev/null 2>&1 || true
  docker rm -fv "$kc" "$db" >/dev/null 2>&1 || true
  docker network rm "$prefix" >/dev/null 2>&1 || true
}
trap cleanup EXIT
docker network create "$prefix"
POSTGRES_PASSWORD=$(openssl rand -hex 24)
export POSTGRES_PASSWORD MUNICITY_DB_PASSWORD="$POSTGRES_PASSWORD"
docker run -d --network "$prefix" --name "$db" \
  -e POSTGRES_USER=municity -e POSTGRES_PASSWORD postgres:16-alpine
until docker exec "$db" pg_isready -h 127.0.0.1 -U municity; do
  (( SECONDS < 90 )) || exit 1
  sleep 2
done

network="$prefix"
options=()
if [[ -d src/main/oidc ]]; then
  # Le profil A08 n'accepte HTTP que sur la boucle locale. Aucun port publié.
  mkdir -p target/ci/import
  echo '{"realm":"municity","enabled":true}' > target/ci/import/municity-realm.json
  docker create --name "$kc" --network "$prefix" \
    quay.io/keycloak/keycloak:26.4.7 start-dev --http-port=8189 --import-realm
  docker cp target/ci/import "$kc:/opt/keycloak/data/"
  docker start "$kc"
  network="container:$kc"
  until docker run --rm --network "$network" --entrypoint curl municity-core:ci \
      -fsS http://127.0.0.1:8189/realms/municity/.well-known/openid-configuration >/dev/null; do
    (( SECONDS < 210 )) || exit 1
    sleep 3
  done
  MUNICITY_OIDC_CLIENT_SECRET=$(openssl rand -hex 24)
  export MUNICITY_OIDC_CLIENT_SECRET
  options=(-e MUNICITY_OIDC_ISSUER=http://127.0.0.1:8189/realms/municity
           -e MUNICITY_OIDC_CLIENT_ID=municity-core -e MUNICITY_OIDC_CLIENT_SECRET
           -e MUNICITY_PUBLIC_URL=http://127.0.0.1:8080/municity)
fi

docker run -d --network "$network" --name "$core" "${options[@]}" \
  -e "MUNICITY_DB_URL=jdbc:postgresql://$db:5432/municity" \
  -e MUNICITY_DB_USER=municity -e MUNICITY_DB_PASSWORD municity-core:ci
while true; do
  case "$(docker inspect -f '{{.State.Health.Status}}' "$core")" in
    healthy) break ;;
    starting) (( SECONDS < 330 )) || exit 1; sleep 3 ;;
    *) exit 1 ;;
  esac
done
docker exec "$core" curl -fsS http://127.0.0.1:8080/municity/ | grep -F 'Bienvenue sur MuniCity'
