# Code signing policy / Signierrichtlinie

## Code signing policy

Free code signing provided by [SignPath.io](https://about.signpath.io/), certificate by [SignPath Foundation](https://signpath.org/).

- **Project:** ZeitPlaner (`chaotiKKK/ZeitPlaner`), source code under the MIT license.
- **Signed artifact:** only `ZeitPlaner.exe` built by the GitHub Actions workflow [`.github/workflows/sign-windows.yml`](../.github/workflows/sign-windows.yml) from this repository. The bundled Temurin JRE, Launch4j launcher components, and other third-party files are not separately signed by this policy.
- **Committers and reviewers:** repository owner [`chaotiKKK`](https://github.com/chaotiKKK).
- **Approvers:** repository owner [`chaotiKKK`](https://github.com/chaotiKKK); every release signing request is approved manually in SignPath.
- **Privacy policy:** [PRIVACY.md](../PRIVACY.md) (Deutsch/English).
- **Release process:** manually dispatched GitHub Actions workflow → unsigned `ZeitPlaner.exe` uploaded as workflow artifact → SignPath signing request → manual approval → signed EXE verified, repackaged into the portable ZIP, and offered as workflow artifact. Signatures can be verified on Windows with `Get-AuthenticodeSignature .\ZeitPlaner.exe` (status `Valid`).

**Current status (1.7.0):** The workflow, SignPath artifact configuration (`.signpath/artifact-configuration.xml`), and documentation are prepared. The SignPath Foundation application and repository setup still require the repository owner's account and manual approval. Until the first signing request is approved, locally built and attached EXE files remain unsigned and Windows SmartScreen may show a warning. No certificate private key or token is stored in this repository.

## Einrichtung bei SignPath Foundation

1. Auf <https://signpath.org/apply.html> bewerben (Open-Source-Projekt, MIT-Lizenz, veröffentlichtes Release vorhanden). Die Freigabe ist manuell und nicht garantiert.
2. In SignPath die vertrauenswürdige Build-Umgebung **GitHub.com** mit `chaotiKKK/ZeitPlaner` verknüpfen (GitHub App installieren).
3. Projekt anlegen: Slug `ZeitPlaner`; Signing Policy `release-signing` (manuelle Freigabe pro Release); Artifact Configuration `windows-exe` mit dem Inhalt aus [`.signpath/artifact-configuration.xml`](../.signpath/artifact-configuration.xml).
4. Im GitHub-Repository unter **Settings → Secrets and variables → Actions**:
   - Secret `SIGNPATH_API_TOKEN` (SignPath-API-Token eines Nutzers mit Einreichungsrecht)
   - Variable `SIGNPATH_ORGANIZATION_ID`
   - Optional: Variablen `SIGNPATH_PROJECT_SLUG`, `SIGNPATH_SIGNING_POLICY_SLUG`, `SIGNPATH_ARTIFACT_CONFIGURATION_SLUG` (Standardwerte: `ZeitPlaner`, `release-signing`, `windows-exe`)
5. Workflow **Build and sign Windows package** starten, Version `1.7.0` bestätigen und die Signing-Anfrage in SignPath freigeben. Der Workflow wartet bis zu 4 Stunden, prüft die Authenticode-Signatur mit `osslsigncode`, baut das ZIP mit `./scripts/repackage-windows-signed.sh` neu und stellt es als GitHub-Actions-Artefakt bereit.
6. Das signierte Artefakt herunterladen, auf einem Windows-Rechner mit `Get-AuthenticodeSignature` prüfen und dem GitHub-Release beilegen. Der private SignPath-Token bleibt ausschließlich in GitHub Secrets.

## Alternative: eigenes vertrauenswürdiges Zertifikat

Ein eigenes OV-/EV-Code-Signing-Zertifikat (z. B. über Azure Trusted Signing, DigiCert KeyLocker, Sectigo, SSL.com oder Certum Cloud Signing) ist ebenfalls möglich. Seit 2023 müssen private Schlüssel bei öffentlichen Zertifizierungsstellen in einem HSM bzw. Cloud-Signing-Dienst liegen; ein einfaches PFX im Repository ist nicht zulässig. Dafür ist ein kostenpflichtiges Konto mit Identitätsprüfung nötig. Der SignPath-Workflow ist der vorbereitete kostenlose Weg für dieses Open-Source-Projekt; ein eigener Zertifikatsdienst kann später als zusätzlicher Workflow-Schritt ergänzt werden.

## English summary

This project uses **SignPath Foundation** for free code signing of `ZeitPlaner.exe` built on GitHub-hosted runners. Every signing request needs manual approval by the repository owner (`chaotiKKK`). Only the project-built EXE is signed; bundled third-party JRE files are not re-signed. Privacy policy: [PRIVACY.md](../PRIVACY.md). The workflow and artifact configuration are ready, but the SignPath application/approval is pending, so current local builds remain unsigned (SmartScreen warning possible).
