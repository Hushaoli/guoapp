#!/usr/bin/env bash
set -euo pipefail

REPO_URL="https://github.com/Hushaoli/guoapp.git"
BRANCH="main"
COMMIT_MSG="${1:-deploy 影视 (LeafShell) $(date '+%Y-%m-%d %H:%M:%S')}"

# Ensure running in project root
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$SCRIPT_DIR"

# Read GitHub Token from env or interactive prompt
TOKEN="${GITHUB_TOKEN:-}"
if [ -z "$TOKEN" ]; then
  read -rsp "请输入 GitHub Token (输入时不会显示): " TOKEN
  echo
fi
if [ -z "$TOKEN" ]; then
  echo "错误：Token 不能为空。"
  exit 1
fi

# Build basic auth header safely without storing token in .git/config
AUTH_B64="$(printf 'x-access-token:%s' "$TOKEN" | base64 | tr -d '\n')"

# Recreate a clean single-commit repo so remote files are completely replaced
rm -rf .git
git init -b "$BRANCH"
git config user.name "${GIT_USER_NAME:-Hushaoli}"
git config user.email "${GIT_USER_EMAIL:-Hushaoli@users.noreply.github.com}"

git add -A
git commit -m "$COMMIT_MSG"

echo "正在清空并强制覆盖推送到 $REPO_URL ($BRANCH) ..."
git -c "http.extraHeader=AUTHORIZATION: basic $AUTH_B64" \
  push --force "$REPO_URL" "HEAD:refs/heads/$BRANCH"

unset TOKEN AUTH_B64
echo "上传完成！请在 GitHub Actions 查看编译进度："
echo "https://github.com/Hushaoli/zj/tree/zj"
