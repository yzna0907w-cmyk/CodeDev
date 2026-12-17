from pathlib import Path
import shutil
import cairosvg
from PIL import Image

source = Path(__file__).resolve().parent
source_png = source / "source-png"
output = source / "build" / "discord-assets"
output.mkdir(parents=True, exist_ok=True)

if source_png.is_dir() and any(source_png.glob("*.png")):
    expected = {
        "codedev", "lang_html", "lang_css", "lang_javascript", "lang_typescript",
        "lang_python", "lang_rust", "lang_cpp", "lang_c", "lang_java",
        "lang_kotlin", "lang_csharp", "lang_go", "lang_php", "lang_ruby",
        "lang_dart", "lang_swift", "lang_shell", "lang_sql", "lang_json",
        "lang_react", "lang_nodejs", "lang_nextjs", "lang_threejs",
    }
    found = {path.stem for path in source_png.glob("*.png")}
    if found != expected:
        raise SystemExit(f"PNG artwork set mismatch. Missing: {sorted(expected - found)}; extra: {sorted(found - expected)}")
    for name in sorted(expected):
        png = source_png / f"{name}.png"
        with Image.open(png) as image:
            if image.size != (512, 512) or image.mode != "RGBA":
                raise SystemExit(f"{png.name} must be a 512x512 transparent RGBA PNG.")
        shutil.copy2(png, output / png.name)
        print(f"Copied {png.name}")
else:
    for svg in sorted(source.glob("*.svg")):
        png = output / f"{svg.stem}.png"
        cairosvg.svg2png(
            url=str(svg),
            write_to=str(png),
            output_width=1024,
            output_height=1024,
        )
        print(f"Exported fallback {png.name}")
