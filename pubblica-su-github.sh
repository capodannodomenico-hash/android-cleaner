#!/bin/bash
# Pubblica il progetto su GitHub: la compilazione dell'APK parte da sola.
# Richiede git e la GitHub CLI (Arch: sudo pacman -S github-cli | Debian/Ubuntu: sudo apt install gh)
set -e
cd "$(dirname "$(readlink -f "$0")")"

command -v git >/dev/null 2>&1 || { echo "Manca git: installalo (es. sudo pacman -S git)."; exit 1; }
command -v gh  >/dev/null 2>&1 || { echo "Manca la GitHub CLI: sudo pacman -S github-cli  (Debian/Ubuntu: sudo apt install gh)"; exit 1; }

gh auth status >/dev/null 2>&1 || gh auth login

[ -d .git ] || git init -b main
git add -A
NAME="$(git config user.name || true)"
MAIL="$(git config user.email || true)"
git -c user.name="${NAME:-Android Cleaner}" -c user.email="${MAIL:-android-cleaner@users.noreply.github.com}" \
    commit -m "Android Cleaner" || true

GH_USER="$(gh api user -q .login)"
if gh repo view "$GH_USER/android-cleaner" >/dev/null 2>&1; then
  echo "Il repository android-cleaner esiste già: ne aggiorno il contenuto."
  gh auth setup-git
  git remote remove origin 2>/dev/null || true
  git remote add origin "https://github.com/$GH_USER/android-cleaner.git"
  git branch -M main
  git push -u origin main --force
else
  gh repo create android-cleaner --public --source=. --remote=origin --push
fi

echo
echo "Fatto! Su GitHub apri la scheda Actions: tra circa 5-10 minuti l'APK sarà in Releases."
gh repo view --web || true
