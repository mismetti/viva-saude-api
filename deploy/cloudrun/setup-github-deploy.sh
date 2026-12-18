#!/usr/bin/env bash
# VIVA+ Saúde API — liga o GitHub Actions ao Cloud Run sem chave (Workload Identity Federation).
#
# Rode uma vez, depois do primeiro deploy.sh, com o gcloud logado numa conta dona do projeto:
#   PROJECT_ID=vivasaude-back GITHUB_REPO=mismetti/viva-saude-api bash deploy/cloudrun/setup-github-deploy.sh
#
# Cria:
#   - a conta de serviço github-deployer, que só pode enviar imagens e publicar revisões;
#   - o pool "github" e o provedor "github-oidc", que aceitam apenas jobs da branch main de GITHUB_REPO.
# Nada é salvo no GitHub: os ids impressos no fim já estão em .github/workflows/deploy-cloudrun.yml.
set -euo pipefail

: "${PROJECT_ID:?defina PROJECT_ID (ex.: PROJECT_ID=vivasaude-back)}"
: "${GITHUB_REPO:?defina GITHUB_REPO no formato dono/repositorio}"
REGION="${REGION:-southamerica-east1}"
AR_REPO="${AR_REPO:-cloud-run-source-deploy}"
POOL=github
PROVIDER=github-oidc
SA_NAME=github-deployer

G="gcloud --project=$PROJECT_ID --quiet"
PROJECT_NUMBER="$($G projects describe "$PROJECT_ID" --format='value(projectNumber)')"
SA="${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com"
RUN_SA="${PROJECT_NUMBER}-compute@developer.gserviceaccount.com"

echo "==> APIs"
$G services enable iam.googleapis.com iamcredentials.googleapis.com sts.googleapis.com \
  artifactregistry.googleapis.com run.googleapis.com >/dev/null

echo "==> Repositório de imagens $AR_REPO"
$G artifacts repositories describe "$AR_REPO" --location "$REGION" >/dev/null 2>&1 \
  || $G artifacts repositories create "$AR_REPO" --location "$REGION" --repository-format docker >/dev/null

echo "==> Conta de serviço $SA"
$G iam service-accounts describe "$SA" >/dev/null 2>&1 \
  || $G iam service-accounts create "$SA_NAME" --display-name "Deploy pelo GitHub Actions" >/dev/null

# Uma conta recém-criada leva alguns segundos para valer no IAM: repete a atribuição até aceitar.
retry() {
  local i
  for i in 1 2 3 4 5 6 7 8 9 10; do
    "$@" >/dev/null 2>&1 && return 0
    sleep 6
  done
  "$@" >/dev/null
}

echo "==> Permissões mínimas da conta de deploy"
# Enviar imagens só para este repositório.
retry $G artifacts repositories add-iam-policy-binding "$AR_REPO" --location "$REGION" \
  --member "serviceAccount:$SA" --role roles/artifactregistry.writer
# Publicar revisões (não altera quem pode acessar o serviço).
retry $G projects add-iam-policy-binding "$PROJECT_ID" --member "serviceAccount:$SA" \
  --role roles/run.developer --condition=None
# A revisão roda com a conta padrão do Cloud Run; o deploy precisa poder "usar" essa conta.
retry $G iam service-accounts add-iam-policy-binding "$RUN_SA" \
  --member "serviceAccount:$SA" --role roles/iam.serviceAccountUser

echo "==> Pool e provedor de identidade do GitHub"
$G iam workload-identity-pools describe "$POOL" --location global >/dev/null 2>&1 \
  || $G iam workload-identity-pools create "$POOL" --location global --display-name "GitHub Actions" >/dev/null
CONDITION="assertion.repository == '${GITHUB_REPO}' && assertion.ref == 'refs/heads/main'"
if $G iam workload-identity-pools providers describe "$PROVIDER" --location global \
     --workload-identity-pool "$POOL" >/dev/null 2>&1; then
  $G iam workload-identity-pools providers update-oidc "$PROVIDER" --location global \
    --workload-identity-pool "$POOL" --attribute-condition "$CONDITION" >/dev/null
else
  $G iam workload-identity-pools providers create-oidc "$PROVIDER" --location global \
    --workload-identity-pool "$POOL" --display-name "GitHub OIDC" \
    --issuer-uri "https://token.actions.githubusercontent.com" \
    --attribute-mapping "google.subject=assertion.sub,attribute.repository=assertion.repository,attribute.ref=assertion.ref" \
    --attribute-condition "$CONDITION" >/dev/null
fi

echo "==> Só jobs de $GITHUB_REPO podem agir como $SA"
retry $G iam service-accounts add-iam-policy-binding "$SA" --role roles/iam.workloadIdentityUser \
  --member "principalSet://iam.googleapis.com/projects/${PROJECT_NUMBER}/locations/global/workloadIdentityPools/${POOL}/attribute.repository/${GITHUB_REPO}"

echo
echo "==> Pronto. Valores usados no workflow:"
echo "    WIF_PROVIDER: projects/${PROJECT_NUMBER}/locations/global/workloadIdentityPools/${POOL}/providers/${PROVIDER}"
echo "    DEPLOY_SA:    $SA"
