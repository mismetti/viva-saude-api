#!/usr/bin/env bash
# VIVA+ Saúde API — deploy no Google Cloud Run.
#
# Uso (na raiz do repositório da API, no Cloud Shell ou com o gcloud instalado e logado):
#   PROJECT_ID=meu-projeto CORS_ALLOWED_ORIGINS=https://meusite.com.br bash deploy/cloudrun/deploy.sh
#
# Na primeira execução o script pergunta os dados do banco (Neon) e cria os segredos no
# Secret Manager. Nas seguintes, reaproveita os segredos e só publica a versão nova.
# Nenhum segredo fica em arquivo, no git ou na linha de comando.
set -euo pipefail

: "${PROJECT_ID:?defina PROJECT_ID (ex.: PROJECT_ID=vivasaude-back)}"
: "${CORS_ALLOWED_ORIGINS:?defina CORS_ALLOWED_ORIGINS com o endereço do site (ex.: https://meusite.com.br)}"
REGION="${REGION:-southamerica-east1}"     # São Paulo, perto do Neon (sa-east-1)
SERVICE="${SERVICE:-viva-saude-api}"
MIN_INSTANCES="${MIN_INSTANCES:-0}"         # 1 = sem espera na primeira requisição (tem custo)
MAX_INSTANCES="${MAX_INSTANCES:-3}"
DOCUMENTS_BUCKET="${DOCUMENTS_BUCKET:-${PROJECT_ID}-documentos}"   # arquivos dos documentos clínicos

cd "$(dirname "$0")/../.."
G="gcloud --project=$PROJECT_ID --quiet"

echo "==> Ativando as APIs necessárias em $PROJECT_ID"
$G services enable run.googleapis.com cloudbuild.googleapis.com artifactregistry.googleapis.com \
  secretmanager.googleapis.com storage.googleapis.com >/dev/null

# Cria o segredo só se ele ainda não existir. Valor lido do stdin, nunca como argumento.
ensure_secret() {
  local name="$1" prompt="$2" mode="${3:-ask}" value
  if $G secrets describe "$name" >/dev/null 2>&1; then
    echo "    segredo $name já existe (mantido)"
    return
  fi
  if [ "$mode" = random ]; then
    value="$(openssl rand -base64 48 | tr -d '\n')"
  else
    read -r -s -p "    $prompt: " value; echo
    [ -n "$value" ] || { echo "valor vazio para $name" >&2; exit 1; }
  fi
  printf '%s' "$value" | $G secrets create "$name" --replication-policy=automatic --data-file=- >/dev/null
  echo "    segredo $name criado"
}

echo "==> Segredos no Secret Manager"
echo "    (DB_URL no formato jdbc:postgresql://<host-do-neon-SEM-pooler>/vivasaude?sslmode=require)"
ensure_secret vs-db-url      "DB_URL (jdbc:postgresql://...)"
ensure_secret vs-db-username "DB_USERNAME (ex.: neondb_owner)"
ensure_secret vs-db-password "DB_PASSWORD"
ensure_secret vs-jwt-secret  "" random
ensure_secret vs-audit-pepper "" random

echo "==> Permissão de leitura dos segredos para a conta de serviço do Cloud Run"
PROJECT_NUMBER="$($G projects describe "$PROJECT_ID" --format='value(projectNumber)')"
RUN_SA="${PROJECT_NUMBER}-compute@developer.gserviceaccount.com"
for s in vs-db-url vs-db-username vs-db-password vs-jwt-secret vs-audit-pepper; do
  $G secrets add-iam-policy-binding "$s" --member="serviceAccount:$RUN_SA" \
    --role=roles/secretmanager.secretAccessor >/dev/null
done

# Em projetos novos o Cloud Build roda com essa mesma conta e precisa do papel Cloud Run Builder.
$G projects add-iam-policy-binding "$PROJECT_ID" --member="serviceAccount:$RUN_SA" \
  --role=roles/run.builder --condition=None >/dev/null

echo "==> Bucket privado dos documentos clínicos: gs://$DOCUMENTS_BUCKET"
$G storage buckets describe "gs://$DOCUMENTS_BUCKET" >/dev/null 2>&1 \
  || $G storage buckets create "gs://$DOCUMENTS_BUCKET" --location "$REGION" \
       --uniform-bucket-level-access --public-access-prevention >/dev/null
# A API só cria e lê arquivos: não pode apagar nem sobrescrever (correção muda só metadados).
for role in roles/storage.objectCreator roles/storage.objectViewer; do
  $G storage buckets add-iam-policy-binding "gs://$DOCUMENTS_BUCKET" --member="serviceAccount:$RUN_SA" \
    --role="$role" >/dev/null
done

echo "==> Build (Cloud Build, a partir do Dockerfile) e deploy em $REGION"
# "^@^" troca o separador das variáveis para @, porque CORS_ALLOWED_ORIGINS pode ter vírgulas.
$G run deploy "$SERVICE" \
  --source . \
  --region "$REGION" \
  --allow-unauthenticated \
  --port 8080 \
  --cpu 1 --memory 1Gi \
  --cpu-boost \
  --min-instances "$MIN_INSTANCES" --max-instances "$MAX_INSTANCES" \
  --concurrency 80 --timeout 60 \
  --set-env-vars "^@^SPRING_PROFILES_ACTIVE=prod@CORS_ALLOWED_ORIGINS=${CORS_ALLOWED_ORIGINS}@REFRESH_COOKIE_SAME_SITE=None@SERVER_FORWARD_HEADERS_STRATEGY=native@DB_POOL_SIZE=5@DOCUMENTS_BUCKET=${DOCUMENTS_BUCKET}" \
  --set-secrets "DB_URL=vs-db-url:latest,DB_USERNAME=vs-db-username:latest,DB_PASSWORD=vs-db-password:latest,JWT_SECRET=vs-jwt-secret:latest,AUDIT_IP_PEPPER=vs-audit-pepper:latest"

URL="$($G run services describe "$SERVICE" --region "$REGION" --format='value(status.url)')"
echo
echo "==> Pronto: $URL"
echo "    Teste:  curl $URL/actuator/health"
echo "    Front:  VITE_API_URL=$URL em .env.hostgator(.local) e npm run build:hostgator"
