"""Contrôles locaux et GitHub Actions. Lancer depuis la racine du dépôt."""
import os
import re
import shutil
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

MAVEN = shutil.which("mvn") or "mvn"
OWASP = "org.owasp:dependency-check-maven:13.1.0:check"
# node:24-alpine
NODE = "node@sha256:deb5d6677935319519001805859a80efb24b45a7e9e291f574809f3b938eba6f"
# aquasec/trivy:0.77.0
TRIVY = "aquasec/trivy@sha256:6c905f47039ccead7e05e9c452b9a880e02d5a410d7eb6b70fa71fd9f7f54a36"
OUT = Path("target/ci")


def modules():
    """Un contexte Docker par application Maven. Pas de chemins arbitraires en entrée."""
    found = {"municity-core": Path(".")}
    for folder in [Path("gateway"), *sorted(Path("services").glob("*"))]:
        if not folder.is_dir():
            continue
        if not ((folder / "pom.xml").is_file() or (folder / "Dockerfile").is_file()):
            continue
        if folder.is_symlink() or not re.fullmatch(r"[a-z0-9]+(?:-[a-z0-9]+)*", folder.name):
            raise ValueError(f"Chemin de module invalide : {folder}")
        image = f"municity-{folder.name}"
        if image in found:
            raise ValueError(f"Image en double : {image}")
        found[image] = folder
    for folder in found.values():
        for required in ("pom.xml", "Dockerfile"):
            if not (folder / required).is_file():
                raise ValueError(f"Fichier absent : {folder / required}")
    return found


def check_coverage(report):
    # JaCoCo peut ignorer le contrôle si aucune donnée n'a été collectée.
    counter = ET.parse(report).getroot().find("./counter[@type='LINE']")
    if counter is None:
        raise ValueError("Compteur LINE absent du rapport JaCoCo")
    covered, missed = int(counter.get("covered")), int(counter.get("missed"))
    if covered <= 0 or covered * 100 < (covered + missed) * 60:
        raise ValueError(f"Couverture inférieure à 60 % : {covered}/{covered + missed}")
    print(f"JaCoCo : {covered}/{covered + missed} lignes couvertes", flush=True)


# Ces modules exécutent leurs scénarios réseau ou Spring avec Surefire.
SUREFIRE_INTEGRATION = {
    Path("gateway"): ("ma.municity.gateway.GatewayRoutingTest",
                      "routesCoreAndPropagatesCorrelationAndAuthorization"),
    Path("services/notification-service"): ("ma.municity.notification.EmailDispatchTest",
                                            "smtpEmailSenderSpeaksValidSmtpToLocalServer"),
    Path("services/registry-simulator"): ("ma.municity.registry.RegistrySimulatorTest",
                                          "returnsKnownAndUnknownHouseholdsOverSoap"),
    Path("services/tax-service"): ("ma.municity.tax.TaxServiceIntegrationTest",
                                   "annualEmissionIsUniquePerAssetAndYearAndOtherHouseholdCannotReadIt"),
    Path("services/report-service"): ("ma.municity.report.ReportFlowTest",
                                      "citizenSubmitsAndTechnicianProcessesWithOwnershipChecks"),
}


def check_integration(folder):
    reports = (folder / "target/failsafe-reports").glob("TEST-*.xml")
    for report in reports:
        root = ET.parse(report).getroot()
        if int(root.get("tests")) > int(root.get("skipped", "0")):
            return
    if folder in SUREFIRE_INTEGRATION:
        suite, method = SUREFIRE_INTEGRATION[folder]
        report = folder / "target/surefire-reports" / f"TEST-{suite}.xml"
        if report.is_file():
            case = ET.parse(report).find(f"./testcase[@name='{method}']")
            if case is not None and all(case.find(tag) is None for tag in ("skipped", "failure", "error")):
                return
    raise ValueError(f"{folder} : aucun test d'intégration validé")


def verify(apps):
    for name, folder in apps.items():
        print(f"Vérification de {name}", flush=True)
        args = ["-Poidc"] if folder == Path(".") and Path("src/main/oidc").is_dir() else []
        subprocess.run([MAVEN, "-B", "-ntp", *args, "clean", "verify"], cwd=folder, check=True)
        check_integration(folder)
    check_coverage(Path("target/site/jacoco/jacoco.xml"))
    contracts = Path("docs/contracts")
    if (contracts / "tests/verify-contracts.mjs").is_file():
        subprocess.run(["docker", "run", "--rm", "--user", "node",
                        "-v", f"{contracts.resolve()}:/contracts:ro", NODE, "sh", "-ec",
                        "cp -R /contracts /tmp/contracts && cd /tmp/contracts/tests; "
                        "if [ -f package.json ]; then npm ci --ignore-scripts --no-audit --no-fund; fi; "
                        "node --test verify-contracts.mjs"], check=True)

    OUT.mkdir(parents=True, exist_ok=True)
    settings = {
        "sonar.sources": ("src/main",),
        "sonar.tests": ("src/test",),
        "sonar.java.binaries": ("target/classes",),
        "sonar.junit.reportPaths": ("target/surefire-reports", "target/failsafe-reports"),
        "sonar.coverage.jacoco.xmlReportPaths": ("target/site/jacoco/jacoco.xml",),
    }
    with (OUT / "sonar.properties").open("w", encoding="utf-8") as out:
        print("sonar.javascript.lcov.reportPaths=target/ci/ui.lcov", file=out)
        # PostgreSQL distinguishes the empty string from NULL, unlike Oracle PL/SQL.
        print("sonar.issue.ignore.multicriteria=v15,v16", file=out)
        for key, migration in (("v15", "V15__instruction"), ("v16", "V16__decisions")):
            prefix = f"sonar.issue.ignore.multicriteria.{key}"
            print(f"{prefix}.ruleKey=plsql:NullComparison", file=out)
            print(f"{prefix}.resourceKey=src/main/resources/db/migration/{migration}.sql", file=out)
        for key, paths in settings.items():
            entries = [(folder / p).as_posix() for folder in apps.values() for p in paths if (folder / p).exists()]
            if entries:
                print(f"{key}={','.join(entries)}", file=out)


def dependencies(apps):
    cache = Path.home() / ".cache/municity/owasp"
    failed = []
    for name, folder in apps.items():
        args = [MAVEN, "-B", "-ntp", OWASP, "-Dformats=HTML,JSON", "-DfailOnError=true",
                "-DfailBuildOnCVSS=9", f"-DdataDirectory={cache}"]
        if os.getenv("NVD_API_KEY"):
            args.append("-DnvdApiKeyEnvironmentVariable=NVD_API_KEY")
        result = subprocess.run(args, cwd=folder)
        reports = [folder / f"target/dependency-check-report.{ext}" for ext in ("html", "json")]
        if result.returncode or not all(report.is_file() for report in reports):
            failed.append(name)
    if failed:
        sys.exit(f"Échec OWASP Dependency-Check : {', '.join(failed)}")


def images(apps):
    archive = OUT / "images"
    archive.mkdir(parents=True, exist_ok=True)
    failed = []
    for name, folder in apps.items():
        try:
            tag = name + ":ci"
            options = ["--build-arg", "OIDC=true"] if name == "municity-core" and Path("src/main/oidc").is_dir() else []
            subprocess.run(["docker", "build", *options, "-t", tag, str(folder)], check=True)
            user = subprocess.check_output(["docker", "image", "inspect", "--format",
                                            "{{.Config.User}}", tag], text=True).strip()
            if user.split(":")[0] in ("", "root", "0"):
                raise ValueError(f"Utilisateur root dans {name}")
            subprocess.run(["docker", "save", "-o", str(archive / f"{name}.tar"), tag], check=True)
            with (OUT / f"trivy-{name}.json").open("wb") as report:
                subprocess.run(["docker", "run", "--rm", "-v", f"{archive.resolve()}:/images:ro",
                                "-v", "municity-a12-trivy:/cache", TRIVY, "image", "--cache-dir", "/cache",
                                "--input", f"/images/{name}.tar", "--scanners", "vuln", "--timeout", "20m",
                                "--exit-code", "1", "--severity", "CRITICAL", "--format", "json",
                                "--no-progress"], stdout=report, check=True)
        except (subprocess.CalledProcessError, ValueError) as error:
            print(f"{name} : {error}", file=sys.stderr)
            failed.append(name)
    if failed:
        sys.exit(f"Échec de construction ou de contrôle Trivy : {', '.join(failed)}")


if __name__ == "__main__":
    operations = {"verify": verify, "dependencies": dependencies, "images": images}
    if len(sys.argv) != 2 or sys.argv[1] not in operations:
        sys.exit("Usage: pipeline.py verify|dependencies|images")
    operations[sys.argv[1]](modules())
