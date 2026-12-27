#!/usr/bin/env bash
# Check the optimized artifacts on CI or locally without signing, installing or contacting Play.
set -euo pipefail
cd "$(dirname "$0")/.."
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?Set ANDROID_HOME or ANDROID_SDK_ROOT}}"
analyzer="$sdk/cmdline-tools/latest/bin/apkanalyzer"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

verify_apk() {
  local edition="$1" package="$2" apk
  local files=(app/build/outputs/apk/"$edition"/release/*.apk)
  if [[ -n "${3:-}" ]]; then files=("$3"); fi
  if [[ ${#files[@]} -ne 1 || ! -f "${files[0]}" ]]; then
    echo "Expected one $edition release APK. Rebuild from clean outputs." >&2
    return 1
  fi
  apk="${files[0]}"
  [[ "$("$analyzer" manifest application-id "$apk")" == "$package" ]] || {
    echo "Expected $package in $apk" >&2
    return 1
  }
  "$analyzer" manifest permissions "$apk" > "$work/$edition.permissions"
  "$analyzer" dex packages "$apk" > "$work/$edition.packages"
  grep -Fq 'com.hilight.core.AdbHelper' "$work/$edition.packages"
  grep -Fq 'com.hilight.studio.HiLightUserService' "$work/$edition.packages"
  grep -Fq 'com.hilight.studio.ShizukuMusicCapture' "$work/$edition.packages"
  grep -Fxq android.permission.RECORD_AUDIO "$work/$edition.permissions"
  grep -Fxq android.permission.MODIFY_AUDIO_SETTINGS "$work/$edition.permissions"
  if grep -Fxq android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION "$work/$edition.permissions"; then
    echo "Unexpected screen capture permission in $edition" >&2
    exit 1
  fi
  if [[ "$edition" = play ]]; then
    unzip -p "$apk" 'classes*.dex' > "$work/play.dex"
    if LC_ALL=C grep -aFq 'api.github.com/repos/' "$work/play.dex"; then
      echo "Play APK contains the GitHub updater" >&2
      return 1
    fi
  fi
  echo "$edition entry points and $package verified"
}

# The signing script can verify the exact Play APK without requiring a GitHub build.
if [[ $# -eq 0 ]]; then
  verify_apk github ca.saboor.beacon
  grep -Fxq android.permission.QUERY_ALL_PACKAGES "$work/github.permissions"
  if grep -Fxq com.android.vending.BILLING "$work/github.permissions"; then
    echo "GitHub APK contains the Play billing permission" >&2
    exit 1
  fi
elif [[ $# -ne 1 || ! -f $1 ]]; then
  echo "Usage: $0 [SIGNED_PLAY_APK]" >&2
  exit 2
fi
verify_apk play ca.saboor.beacon.play "${1:-}"
for permission in com.android.vending.BILLING android.permission.INTERNET android.permission.ACCESS_NETWORK_STATE; do
  grep -Fxq "$permission" "$work/play.permissions" || { echo "Missing $permission in Play" >&2; exit 1; }
done
if grep -Fxq android.permission.QUERY_ALL_PACKAGES "$work/play.permissions"; then
  echo "Play APK contains the broad app inventory permission" >&2
  exit 1
fi
test -s app/build/outputs/bundle/playRelease/app-play-release.aab
echo "Play bundle and distribution boundaries verified"
