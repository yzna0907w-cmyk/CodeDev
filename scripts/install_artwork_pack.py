from pathlib import Path, PurePosixPath
from zipfile import ZipFile
from PIL import Image
import shutil
import tempfile

ROOT = Path(__file__).resolve().parents[1]
ARCHIVE = ROOT / "artwork" / "CodeDev_Artwork_Pack.zip"
ASSET_DIR = ROOT / "discord-assets" / "source-png"
LAUNCHER_DIR = ROOT / "app" / "src" / "main" / "res" / "drawable-nodpi"
FALLBACK_LAUNCHER = ROOT / "app" / "src" / "main" / "res" / "drawable" / "ic_launcher_y7z.xml"

EXPECTED = {
    "codedev", "lang_html", "lang_css", "lang_javascript", "lang_typescript",
    "lang_python", "lang_rust", "lang_cpp", "lang_c", "lang_java",
    "lang_kotlin", "lang_csharp", "lang_go", "lang_php", "lang_ruby",
    "lang_dart", "lang_swift", "lang_shell", "lang_sql", "lang_json",
    "lang_react", "lang_nodejs", "lang_nextjs", "lang_threejs",
}

if not ARCHIVE.is_file():
    print("Artwork ZIP not uploaded yet; keeping the existing fallback launcher and artwork.")
    raise SystemExit(0)

with tempfile.TemporaryDirectory(prefix="codedev-artwork-") as temp:
    temp_root = Path(temp)
    with ZipFile(ARCHIVE) as archive:
        for info in archive.infolist():
            raw = PurePosixPath(info.filename)
            if raw.is_absolute() or ".." in raw.parts:
                raise SystemExit(f"Unsafe artwork archive path: {info.filename}")
            if not raw.parts or raw.parts[0] != "CodeDev_Artwork_Pack":
                continue
            relative = PurePosixPath(*raw.parts[1:])
            if relative.parts[:1] == ("discord-assets",) and relative.suffix == ".png":
                target = temp_root / relative.name
                target.write_bytes(archive.read(info))
            elif relative.as_posix() == "app-icon/ic_launcher_y7z.png":
                target = temp_root / "ic_launcher_y7z.png"
                target.write_bytes(archive.read(info))

    found = {p.stem for p in temp_root.glob("lang_*.png")}
    if not (temp_root / "codedev.png").is_file() or found | {"codedev"} != EXPECTED:
        missing = sorted(EXPECTED - (found | ({"codedev"} if (temp_root / "codedev.png").is_file() else set())))
        raise SystemExit("Artwork pack is incomplete. Missing: " + ", ".join(missing))

    for name in EXPECTED:
        image_path = temp_root / f"{name}.png"
        with Image.open(image_path) as image:
            if image.size != (512, 512) or image.mode != "RGBA":
                raise SystemExit(f"{image_path.name} must be a 512x512 transparent RGBA PNG.")
            if image.getchannel("A").getextrema()[0] != 0:
                raise SystemExit(f"{image_path.name} does not contain transparent pixels.")

    launcher = temp_root / "ic_launcher_y7z.png"
    if not launcher.is_file():
        raise SystemExit("Artwork pack is missing app-icon/ic_launcher_y7z.png.")
    with Image.open(launcher) as image:
        if image.size != (512, 512) or image.mode != "RGBA":
            raise SystemExit("Launcher foreground must be a 512x512 transparent RGBA PNG.")

    ASSET_DIR.mkdir(parents=True, exist_ok=True)
    for name in EXPECTED:
        shutil.copy2(temp_root / f"{name}.png", ASSET_DIR / f"{name}.png")
    LAUNCHER_DIR.mkdir(parents=True, exist_ok=True)
    shutil.copy2(launcher, LAUNCHER_DIR / "ic_launcher_y7z.png")
    FALLBACK_LAUNCHER.unlink(missing_ok=True)

print(f"Installed {len(EXPECTED)} transparent Discord PNG assets and the Y7Z launcher icon.")
