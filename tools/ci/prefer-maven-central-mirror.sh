#!/usr/bin/env bash
set -euo pipefail

# Shared CI runner IPs are sometimes rate-limited by Maven Central (HTTP 429).
# Keep google first, then insert Google's Maven Central mirror before the
# plugin portal/central without changing the repositories used by local builds.
gradle_user_home="${GRADLE_USER_HOME:-$HOME/.gradle}"
mkdir -p "$gradle_user_home/init.d"
cat > "$gradle_user_home/init.d/swipepp-maven-central-mirror.gradle" <<'EOF'
settingsEvaluated { settings ->
    def addMirror = { repositories ->
        def mirror = repositories.maven { repository ->
            repository.url = settings.uri('https://maven-central.storage-download.googleapis.com/maven2/')
        }
        repositories.remove(mirror)
        repositories.add(1, mirror)
    }
    addMirror(settings.pluginManagement.repositories)
    addMirror(settings.dependencyResolutionManagement.repositories)
}
EOF
