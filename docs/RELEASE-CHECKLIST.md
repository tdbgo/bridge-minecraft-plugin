# Release checklist

## Release decisions

- Bridge source, binaries and `bridge-api` use Apache License 2.0.
- The new candidate is `0.5.0-rc.4` for Paper 26.2 through 26.4 and Java 25. The 26.4 server build is an alpha.
- Complete the manual Paper gate below before publishing a stable `0.5.0`.
- Source is published at `https://github.com/tdbgo/bridge-minecraft-plugin`.
- [Modrinth Beta 0.5.0-rc.3](https://modrinth.com/plugin/bridge-by-playcity-block/version/65A1MHKT) uses the plugin JAR with SHA-256 `acf5576c8b6e48d24b5b676c73ff1baa734f5bd2bb8b1f8ab6b194de213af374`.
- The rc.3 build passed 79 unit tests. An isolated Paper 26.2 server verified bStats participation, the global opt-out, configuration reload and normal shutdown.

## 0.5.0-rc.4 runtime verification

The same plugin JAR (SHA-256 `943521597712d4430ea12b0590e7f15089db4df71c38f2b19a45b5edc170dc69`) ran on Temurin 25.0.4+7 with each [tested Paper build](COMPATIBILITY.md#runtime-target).

- Each isolated server passed 31 transport and provider checks covering REST, scoped actions, idempotency, metrics, JWT, relay delivery, WebSocket replay and slow-consumer closure. Four extra checks verified runtime API reporting, an empty player-location snapshot, command feedback and prefix rejection.
- After a 1,000-event burst, each receiver acknowledged the overflow gap and the relay queue drained. Normal shutdown released the ports and preserved the configuration.
- Paper 26.4 also passed startup with only the default HTTP port changed, Bridge configuration reload, full restart and rejection of the previous instance's replay cursor.
- Tests used a disposable provider, local credentials and no connected players. The teleport check covered the offline-player failure path. Live player movement and Notice integration were outside this run.

The `verifyReleaseReadiness` Gradle task checks the semantic version, dated changelog entry, Apache license, NOTICE and `bridge-api` POM metadata.

## Automated gate

1. Confirm that the changelog contains `## <version> - YYYY-MM-DD`.
2. Run `./gradlew clean assembleRelease -PbridgeVersion=<version> --console=plain`.
3. Run `python ops/verify-release-artifacts.py --plugin build/release/Bridge-<version>.jar --api build/release/bridge-api-<version>.jar --expect-version <version>`.
4. Run the public-surface audit and review every candidate in context.
5. Verify that `build/release/SHA256SUMS` matches every staged JAR and ZIP.

Pushing a `v<version>` tag runs the same release gate, generates provenance attestations and creates a GitHub release only after every check succeeds.

Publish the Git public surface or the generated release bundle. Do not archive the raw working directory: ignored local operator handoffs and staging files are intentionally outside the reusable plugin surface.

## Modrinth gate

1. Use only `build/release/Bridge-<version>.jar` as the primary Modrinth file. Do not upload the raw workspace, release ZIP, developer API JAR, Javadocs, test reports or operator handoffs.
2. Verify the plugin JAR with `ops/verify-release-artifacts.py` and compare its SHA-256 against `build/release/SHA256SUMS` immediately before upload.
3. Use the matching `CHANGELOG.md` section as the version release notes and record the selected metadata during review.
4. For `0.5.0-rc.4`, select version type **Beta**, loader **Paper**, game versions **26.2**, **26.3** and **26.4**, and server-side-only compatibility. Disclose the tested 26.4 alpha build. Do not claim Folia, Bukkit or Spigot compatibility.
5. Complete the runtime checks appropriate to the release type before publishing the Modrinth version. A release candidate remains **Beta** while any stable-release gate is incomplete.
6. Review the resulting project page, tags, disclosures and file hash before submitting it for moderation or making it public.

Review the version, tags and disclosures together before making a release candidate public. An uploaded release candidate is not a stable release.

## Manual Paper gate

Before declaring a stable release, record the following checks on disposable servers running Java 25 for each supported Paper version.

- first startup with the default configuration;
- scoped REST discovery and one read-only action;
- WebSocket authentication, subscribe, reconnect replay and slow-consumer closure;
- JWT validation with a disposable issuer/JWKS;
- relay enrollment, action result and event acknowledgement against a disposable receiver;
- normal shutdown without executor or socket leaks;
- disable and re-enable through a full server restart, never a hot-reload tool.

Record the Paper build, Java build, Bridge JAR SHA-256 and observed results in the release notes.
