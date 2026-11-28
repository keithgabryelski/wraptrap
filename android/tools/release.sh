#!/usr/bin/env bash
# Build the signed release bundle for the version in app/build.gradle.kts and tag it in git.
# Usage: tools/release.sh        (run from anywhere; bump `appVersion` first)
set -euo pipefail
cd "$(dirname "$0")/.."
# The build needs JDK 21 (the default JDK 25 fails), so prefer it over whatever JAVA_HOME is set.
JDK21=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
[ -d "$JDK21" ] && export JAVA_HOME="$JDK21"

version=$(sed -n 's/^val appVersion = "\(.*\)"/\1/p' app/build.gradle.kts)
tag="v$version"
[ -n "$version" ] || { echo "could not read appVersion" >&2; exit 1; }
[ -f keystore.properties ] || { echo "keystore.properties missing: the bundle would be unsigned" >&2; exit 1; }
if git rev-parse -q --verify "refs/tags/$tag" >/dev/null; then
  echo "tag $tag already exists: bump appVersion in app/build.gradle.kts first" >&2; exit 1
fi
if [ -n "$(git status --porcelain -- .)" ]; then
  echo "uncommitted changes under android/: commit them so the tag matches what you ship" >&2; exit 1
fi

./gradlew -q testDebugUnitTest bundleRelease
git tag -a "$tag" -m "WrapTrap $version"
echo "Built $version -> app/build/outputs/bundle/release/app-release.aab"
echo "Tagged $tag (push with: git push origin $tag)"
