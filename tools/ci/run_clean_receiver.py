#!/usr/bin/env python3
"""Boot an isolated real Forge server with ONLY generated blades, SlashBlade and a probe.

No Gradle userdev classes, Tetra or Blade Tetra are put on this receiving server's
classpath. Run after tools/ci/run_suite.py export_package[ _1965 ] and
./gradlew -PexportRuntimeProbe reobfExportRuntimeProbeJar.

Requires network access for the official Forge installer (cached per version).
This is an explicit, expensive acceptance test; it does not run during ordinary CI.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import signal
import subprocess
import threading
import urllib.request
from zipfile import ZipFile

from slashblade_versions import CURSE_IDS

ROOT = Path(__file__).resolve().parents[2]
EXPECTED_SWORDS = frozenset({
    "bt_export_test", "bt_export_custom", "bt_export_custom_second", "bt_export_dangaku",
    "bt_export_reinforced",
})
REQUIRED_MARKERS = (
    "BLADE_EXPORT_RUNTIME_PROBE_PASS",
    "BLADE_EXPORT_PRECISION_CLOCK_PASS",
    "BLADE_EXPORT_PRECISION_RANK_PASS",
    "BLADE_EXPORT_REINFORCED_KNOCKBACK_PASS",
    "BLADE_EXPORT_REINFORCED_ARITHMETIC_PASS",
    "BLADE_EXPORT_CAPABILITY_CONTRACT_PASS",
    "BLADE_EXPORT_SPIRIT_ISOLATION_PASS",
)
# Pinned against the official Forge 1.20.1 download index; never trust a mirror's own digest.
FORGE_INSTALLER_SHA1 = {"1.20.1-47.4.0": "b73203963ea70aee0c38dc58de1f6d16a766605b"}


def inspect_exports(directory: Path, slashblade_version: str, salty_fish: Path | None = None, fusion: tuple[Path, ...] = ()) -> list[Path]:
    if not directory.is_dir():
        raise RuntimeError(f"Missing generated add-on directory: {directory}")
    exports = sorted(directory.glob("*.jar"))
    expected_swords = EXPECTED_SWORDS
    if salty_fish is not None:
        expected_swords = expected_swords | {"bt_export_salty_fish"}
        exports.append(salty_fish)
    if fusion:
        expected_swords = expected_swords | {"bt_export_fusion", "bt_export_fusion_super"}
        exports.extend(fusion)
    if len(exports) != len(expected_swords):
        raise RuntimeError(f"Expected exactly {len(expected_swords)} generated JARs; found {len(exports)}")
    seen = set()
    runtimes = set()
    for file in exports:
        with ZipFile(file) as archive:
            names = set(archive.namelist())
            if len(names) != len(archive.namelist()):
                raise RuntimeError(f"Duplicate entries in {file}")
            if any(re.match(r"data/[^/]+/(recipes|loot_tables)/", name) for name in names):
                raise RuntimeError(f"Generated add-on contains a survival acquisition path: {file}")
            required = {"blade-export.json", "META-INF/mods.toml",
                        "META-INF/jarjar/metadata.json"}
            if not required.issubset(names):
                raise RuntimeError(f"Missing signed package entries in {file}")
            manifest = json.loads(archive.read("blade-export.json"))
            hashes = manifest.get("sha256")
            if not isinstance(hashes, dict) or set(hashes) != names - {"blade-export.json"}:
                raise RuntimeError(f"Invalid sealed package certificate coverage: {file}")
            for entry, expected in hashes.items():
                if hashlib.sha256(archive.read(entry)).hexdigest() != expected:
                    raise RuntimeError(f"Tampered exported JAR entry: {file}: {entry}")
            blade_id = manifest["blade"]
            namespace, separator, blade_name = blade_id.partition(":")
            if not separator or blade_name != "sealed_blade" or namespace not in expected_swords:
                raise RuntimeError(f"Unexpected exported blade ID: {blade_id}")
            if namespace in seen:
                raise RuntimeError(f"Duplicate generated blade: {namespace}")
            seen.add(namespace)
            if namespace == "bt_export_salty_fish":
                prefix = f"assets/{namespace}/model/sealed_blade"
                if not {prefix + ".obj", prefix + ".png"}.issubset(names):
                    raise RuntimeError("Salty Fish fixture must contain its baked model and atlas")
            dependencies = {entry["modId"]: entry["version"] for entry in manifest["dependencies"]}
            if dependencies.get("slashblade") != slashblade_version:
                raise RuntimeError(f"{file} targets SlashBlade {dependencies.get('slashblade')}, "
                                   f"not {slashblade_version}")
            if "tetra" in dependencies or "blade_tetra" in dependencies:
                raise RuntimeError(f"{file} references the source mod")
            descriptor = archive.read("META-INF/mods.toml").decode("utf-8")
            if re.search(r'modId\s*=\s*"(?:tetra|blade_tetra)"', descriptor):
                raise RuntimeError(f"{file} declares an unwanted source dependency")
            nested = json.loads(archive.read("META-INF/jarjar/metadata.json"))["jars"]
            if len(nested) != 1:
                raise RuntimeError(f"{file} must contain exactly one shared runtime")
            info = nested[0]
            if info["identifier"] != {"group": "dev.btsealed", "artifact": "bt-export-runtime"}:
                raise RuntimeError(f"Unexpected nested runtime: {info['identifier']}")
            version = info["version"]["artifactVersion"]
            runtimes.add(version)
            if info["path"] not in names:
                raise RuntimeError(f"Missing runtime binary in {file}")
    if seen != expected_swords or len(runtimes) != 1:
        raise RuntimeError(f"Export identity or shared runtime inconsistent: {seen}, {runtimes}")
    print(f"BLADE_EXPORT_CLEAN_INPUTS_PASS: {len(exports)} independent JARs "
          f"(shared runtime {next(iter(runtimes))}, SlashBlade {slashblade_version})", flush=True)
    return exports


def verify_probe_isolation(path: Path) -> None:
    # Forge places every discovered mod JAR on the module path. A probe class in
    # the real runtime's Java package creates a JPMS split-package ResolutionException.
    with ZipFile(path) as archive:
        names = set(archive.namelist())
        if any(name.startswith("dev/btsealed/runtime/") and name.endswith(".class")
               for name in names):
            raise RuntimeError("Probe JAR contains classes in the standalone runtime module package")
        if "dev/btsealed/probe/ExportRuntimeProbe.class" not in names:
            raise RuntimeError("Probe JAR is missing its independent Forge test entry point")


def find_slashblade(version: str) -> Path:
    suffix = CURSE_IDS[version]
    gradle = Path(os.environ.get("GRADLE_USER_HOME", "~/.gradle")).expanduser()
    cache = gradle / "caches/modules-2/files-2.1/curse.maven/slashblade-resharped-1022428" / suffix
    jars = sorted(cache.glob("**/*.jar"))
    if not jars:
        raise RuntimeError(f"No original SlashBlade {version} JAR in {cache}. "
                           "First run the corresponding Gradle export_package suite.")
    return jars[0]


def fetch_installer(version: str) -> Path:
    expected = FORGE_INSTALLER_SHA1.get(version)
    if not expected:
        raise RuntimeError(f"No independently pinned Forge installer SHA-1 for {version}")
    cache = ROOT / "build/clean-receiver/installers"
    cache.mkdir(parents=True, exist_ok=True)
    destination = cache / f"forge-{version}-installer.jar"

    def valid(path: Path) -> bool:
        return (path.is_file() and path.stat().st_size > 1_000_000
                and hashlib.sha1(path.read_bytes()).hexdigest() == expected)

    if valid(destination):
        return destination
    # Prefer Forge's own Maven. Some CI IPs receive HTTP 403 from its CDN;
    # verified mirrors are a fallback, NEVER a source of trust.
    suffix = f"net/minecraftforge/forge/{version}/forge-{version}-installer.jar"
    urls = [
        f"https://maven.minecraftforge.net/{suffix}",
        f"https://mirror.sjtu.edu.cn/bmclapi/{suffix}",
        f"https://mirror.lzu.edu.cn/bmclapi/{suffix}",
    ]
    temporary = destination.with_suffix(".tmp")
    failures = []
    for url in urls:
        try:
            request = urllib.request.Request(url, headers={
                "User-Agent": "Blade-Tetra-CI-ForgeReceiver/1.0",
                "Accept": "application/java-archive",
            })
            with urllib.request.urlopen(request, timeout=90) as source, temporary.open("wb") as output:
                shutil.copyfileobj(source, output)
            if not valid(temporary):
                raise RuntimeError("downloaded bytes do not match official Forge SHA-1")
            temporary.replace(destination)
            print(f"BLADE_EXPORT_FORGE_INSTALLER_VERIFIED: {version}", flush=True)
            return destination
        except (OSError, RuntimeError) as error:
            failures.append(f"{url}: {error}")
        finally:
            temporary.unlink(missing_ok=True)
    raise RuntimeError("Unable to retrieve verified Forge installer; " + "; ".join(failures))


def run_with_log(args: list[str], directory: Path, path: Path, timeout: int) -> str:
    print("Running:", " ".join(args), flush=True)
    with path.open("w", encoding="utf-8") as output:
        process = subprocess.Popen(args, cwd=directory, stdout=subprocess.PIPE,
                                   stderr=subprocess.STDOUT, text=True, errors="replace",
                                   start_new_session=True)
        timed_out = threading.Event()

        def kill():
            timed_out.set()
            try:
                os.killpg(process.pid, signal.SIGKILL)
            except ProcessLookupError:
                pass

        watchdog = threading.Timer(timeout, kill)
        watchdog.daemon = True
        watchdog.start()
        try:
            for line in process.stdout:
                print(line, end="", flush=True)
                output.write(line)
            status = process.wait()
        finally:
            watchdog.cancel()
    if timed_out.is_set() or status:
        raise RuntimeError(f"{args[0]} failed: exit={status}, timeout={timed_out.is_set()}, log={path}")
    return path.read_text(encoding="utf-8", errors="replace")


def launch_clean_client(receiver: Path, forge_version: str, slashblade_version: str, timeout: int) -> None:
    import minecraft_launcher_lib as launcher

    install = receiver / "client-launcher"
    client = receiver / "client"
    client.mkdir()
    shutil.copytree(receiver / "mods", client / "mods")
    (client / "options.txt").write_text("renderDistance:5\nsimulationDistance:5\nmaxFps:60\n", encoding="utf-8")
    launcher.install.install_minecraft_version("1.20.1", str(install))
    launcher.forge.install_forge_version(forge_version, str(install), java="java")
    options = launcher.utils.generate_test_options()
    options.update({
        "gameDirectory": str(client),
        "executablePath": "java",
        "jvmArguments": ["-Xms512m", "-Xmx3G", "-Dblade_tetra.cleanReceiverClient=true"],
        "customResolution": True,
        "resolutionWidth": "1280",
        "resolutionHeight": "720",
    })
    version = launcher.forge.forge_to_installed_version(forge_version)
    command = launcher.command.get_minecraft_command(version, str(install), options)
    log = run_with_log(["xvfb-run", "-a", *command], client, client / "receiver-client.log", timeout)
    screenshots = ("fish-first-person", "fish-third-person", "fusion-first-person", "fusion-third-person")
    if "CLEAN_RECEIVER_CLIENT_RENDER_PASS" not in log or any(
            not (client / (shot + ".png")).is_file() for shot in screenshots):
        raise RuntimeError("Clean receiver client did not render all baked model views")
    if f"CLEAN_RECEIVER_CLIENT_SLASHBLADE: {slashblade_version}" not in log:
        raise RuntimeError(f"Clean receiver client did not load SlashBlade {slashblade_version}")
    if "CLEAN_RECEIVER_FUSION_TOOLTIP_PASS" not in log:
        raise RuntimeError("Clean receiver client did not verify the fusion tooltips")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--slashblade", choices=tuple(CURSE_IDS), required=True, help="Receiving SlashBlade version")
    parser.add_argument("--source-slashblade", choices=tuple(CURSE_IDS), help="Version recorded by the exporter")
    parser.add_argument("--fixture-dir", type=Path)
    parser.add_argument("--salty-fish-jar", type=Path)
    parser.add_argument("--fusion-jars", type=Path, nargs=2)
    parser.add_argument("--probe-jar", type=Path, default=ROOT / "build/export-runtime/bt-export-runtime-probe.jar")
    parser.add_argument("--forge", default="1.20.1-47.4.0")
    parser.add_argument("--timeout", type=int, default=600)
    parser.add_argument("--client", action="store_true", help="Also render fish and fusion in a source-free client")
    opts = parser.parse_args()
    if opts.client and not (opts.salty_fish_jar and opts.fusion_jars):
        parser.error("--client requires actual Salty Fish and fusion fixtures")

    source = opts.source_slashblade or opts.slashblade
    versioned = ROOT / "build" / f"blade-export-package-smoke-{source}" / "blade-exports"
    legacy = ROOT / "build" / ("blade-export-package-smoke-1965" if source == "1.9.65"
                                else "blade-export-package-smoke") / "blade-exports"
    fixture_dir = opts.fixture_dir or (versioned if versioned.is_dir() or source == "1.9.67" else legacy)
    exports = inspect_exports(fixture_dir, source, opts.salty_fish_jar, tuple(opts.fusion_jars or ()))
    if not opts.probe_jar.is_file():
        raise RuntimeError("Missing receiver probe: run ./gradlew -PexportRuntimeProbe "
                           "reobfExportRuntimeProbeJar first")
    verify_probe_isolation(opts.probe_jar)
    print("BLADE_EXPORT_PROBE_ISOLATION_PASS", flush=True)
    slashblade_jar = find_slashblade(opts.slashblade)
    forge_installer = fetch_installer(opts.forge)
    receiver = ROOT / "build/clean-receiver" / f"{source}-to-{opts.slashblade}"
    if receiver.exists():
        shutil.rmtree(receiver)
    receiver.mkdir(parents=True)
    # Dedicated isolated installation: no project source sets or userdev mods.
    run_with_log(["java", "-jar", str(forge_installer), "--installServer"],
                 receiver, receiver / "installer.log", 600)
    args_file = receiver / "libraries/net/minecraftforge/forge" / opts.forge / "unix_args.txt"
    if not args_file.is_file():
        raise RuntimeError("Forge installer did not produce the dedicated-server launch arguments")
    mods = receiver / "mods"
    mods.mkdir()
    for file in [*exports, slashblade_jar, opts.probe_jar]:
        dst = mods / file.name
        if dst.exists():
            raise RuntimeError(f"Duplicate mod filename: {dst.name}")
        shutil.copy2(file, dst)
    (receiver / "eula.txt").write_text("eula=true\n", encoding="utf-8")
    (receiver / "server.properties").write_text(
        "online-mode=false\nserver-ip=127.0.0.1\nserver-port=0\n"
        "spawn-protection=0\ngenerate-structures=false\n"
        "level-type=minecraft:flat\n", encoding="utf-8")
    (receiver / "user_jvm_args.txt").write_text(
        "-Xms512M\n-Xmx3G\n", encoding="utf-8")
    text = run_with_log(["java", "@user_jvm_args.txt", "@" + str(args_file.relative_to(receiver)), "nogui"],
                        receiver, receiver / "receiver.log", opts.timeout)
    markers = (*REQUIRED_MARKERS, f"CLEAN_RECEIVER_SERVER_SLASHBLADE: {opts.slashblade}")
    if opts.salty_fish_jar is not None:
        markers += ("BLADE_EXPORT_SALTY_FISH_RECEIVER_PASS",)
    if opts.fusion_jars:
        markers += ("BLADE_EXPORT_NATIVE_FUSION_RECEIVER_PASS",)
    missing = [marker for marker in markers if marker not in text]
    if missing:
        raise RuntimeError(f"Receiver exited but did not prove expected behavior: {missing}")
    print(f"BLADE_EXPORT_CLEAN_RECEIVER_PASS: SlashBlade {opts.slashblade}, "
          f"source-free Forge {opts.forge}, {len(exports)} generated blades", flush=True)
    if opts.client:
        launch_clean_client(receiver, opts.forge, opts.slashblade, opts.timeout)


if __name__ == "__main__":
    main()
