#!/usr/bin/env bash
# shellcheck disable=SC2329 # les fonctions inject_* sont appelées par leur nom
# Prouve que la chaîne s'arrête sur de vrais défauts. Chaque cas part d'une copie neuve
# du dépôt, y introduit un défaut, lance l'étape concernée et vérifie qu'elle échoue
# pour la bonne raison. La copie est effacée à la fin, même en cas d'erreur.
#
# Usage : run.sh [test|coverage|secret|dependency|chart|configuration]...   (sans argument : tous)
# Variable : FAILURE_MODULE, le module Maven où injecter les défauts (défaut : le premier).
# shellcheck source=../../.github/scripts/lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/../../.github/scripts/lib.sh"

make_work_dir
copy="$WORK_DIR/repo"

# Copie neuve, avec son propre historique Git pour le scan des secrets.
fresh_copy() {
  rm -rf "$copy"
  export_worktree "$copy"
  git -C "$copy" init --quiet
  commit_copy "copie du dépôt"
}

commit_copy() {
  git -C "$copy" add --all
  git -C "$copy" -c user.name=pipeline-failures -c user.email=test@example.invalid \
    -c commit.gpgsign=false commit --quiet --no-verify -m "$1"
}

# Le module Maven où injecter les défauts Java.
java_module() {
  local modules
  if [ -n "${FAILURE_MODULE:-}" ]; then
    echo "$FAILURE_MODULE"
    return
  fi
  modules="$(bash "$copy/.github/scripts/detect-modules.sh")"
  jq -er '[.[] | select(.type == "maven")][0].path' <<<"$modules" || fail "aucun module Maven"
}

inject_test() {
  module="$(java_module)"
  mkdir -p "$copy/$module/src/test/java/injected"
  cat >"$copy/$module/src/test/java/injected/InjectedFailureTest.java" <<'EOF'
package injected;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class InjectedFailureTest {
  @Test
  void should_fail_on_purpose() {
    assertEquals(1, 2);
  }
}
EOF
  command=(bash "$copy/.github/scripts/build-and-test.sh" "$module" maven)
  expected='InjectedFailureTest'
}

inject_coverage() {
  module="$(java_module)"
  mkdir -p "$copy/$module/src/main/java/injected"
  # Du code que rien ne teste, assez gros pour passer sous le seuil.
  {
    echo 'package injected;'
    echo
    echo 'public final class Untested {'
    echo '  private Untested() {}'
    for i in $(seq 1 600); do
      printf '\n  public static int step%d(int value) {\n    if (value > %d) {\n      return value - 1;\n    }\n    return value + 1;\n  }\n' "$i" "$i"
    done
    echo '}'
  } >"$copy/$module/src/main/java/injected/Untested.java"
  command=(bash "$copy/.github/scripts/build-and-test.sh" "$module" maven)
  expected='Coverage checks have not been met'
}

inject_secret() {
  # Tiré au hasard à chaque lancement : aucun faux secret n'est écrit dans le dépôt.
  local token
  token="ghp_$(head -c 512 /dev/urandom | LC_ALL=C tr -dc 'A-Za-z0-9' | head -c 36)"
  printf 'github_token = "%s"\n' "$token" >"$copy/injected-config.properties"
  commit_copy "ajoute un faux secret"
  command=(bash "$copy/.github/scripts/scan-secrets.sh")
  expected='leaks found'
}

inject_dependency() {
  module="$(java_module)"
  # log4j-core 2.14.1 : CVE-2021-44228 (Log4Shell), critique, avec correctif.
  # La dépendance va dans le <dependencies> du projet, pas dans celui de
  # <dependencyManagement> ni d'un plugin.
  awk '
    /<dependencyManagement>|<build>|<profiles>/ { skip++ }
    /<\/dependencyManagement>|<\/build>|<\/profiles>/ { skip-- }
    { print }
    !done && !skip && /<dependencies>/ {
      print "<dependency><groupId>org.apache.logging.log4j</groupId><artifactId>log4j-core</artifactId><version>2.14.1</version></dependency>"
      done = 1
    }
    END { exit !done }
  ' "$copy/$module/pom.xml" >"$WORK_DIR/pom.xml" || fail "pas de <dependencies> dans $module/pom.xml"
  cp "$WORK_DIR/pom.xml" "$copy/$module/pom.xml"
  command=(bash "$copy/.github/scripts/scan-dependencies.sh")
  expected='CVE-2021-44228'
}

inject_chart() {
  local chart="$copy/infra/charts/collector"
  [ -d "$chart/templates" ] || fail "chart infra/charts/collector absent"
  echo 'broken: {{ .Values.injected.missing }}' >"$chart/templates/injected.yaml"
  command=(bash "$copy/.github/scripts/check-charts.sh")
  expected='nil pointer evaluating'
}

inject_configuration() {
  # Le disque de nos conteneurs ouvert en écriture. Le chart reste valide : seul Trivy le voit,
  # et seulement si le scan rend nos applications.
  local apps="$copy/infra/charts/collector/templates/apps.yaml"
  grep -q '"readOnlyRootFilesystem" true' "$apps" || fail "réglage introuvable dans $apps"
  sed -i 's/"readOnlyRootFilesystem" true/"readOnlyRootFilesystem" false/' "$apps"
  command=(bash "$copy/.github/scripts/scan-dependencies.sh")
  expected='KSV-0014'
}

cases=("$@")
[ ${#cases[@]} -gt 0 ] || cases=(test coverage secret dependency chart configuration)

results=()
failed=0
for name in "${cases[@]}"; do
  declare -F "inject_$name" >/dev/null || fail "cas inconnu : $name"
  echo "######## $name"
  fresh_copy
  "inject_$name"
  log="$REPORT_DIR/pipeline-failure-$name.log"
  status=0
  REPORT_DIR="$WORK_DIR/reports" "${command[@]}" >"$log" 2>&1 || status=$?
  if [ "$status" -eq 0 ]; then
    verdict="RATÉ : l'étape est passée"
    failed=1
  elif ! grep -qF -- "$expected" "$log"; then
    verdict="RATÉ : échec sans « $expected » (voir $log)"
    failed=1
  else
    verdict="OK : échec sur « $expected »"
  fi
  results+=("$name : $verdict")
  echo "$verdict"
done

echo
printf '%s\n' "${results[@]}"
exit "$failed"
